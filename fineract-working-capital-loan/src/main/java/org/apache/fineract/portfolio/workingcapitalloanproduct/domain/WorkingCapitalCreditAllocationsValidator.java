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
package org.apache.fineract.portfolio.workingcapitalloanproduct.domain;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;
import org.springframework.stereotype.Service;

/**
 * Business rules of the {@code creditAllocation} parameter of working capital loan products and loans. The same rules
 * as {@code CreditAllocationsValidator} of progressive loans, except that working capital loans have no interest: a
 * rule based order lists {@code PENALTY}, {@code FEE} and {@code PRINCIPAL} once each.
 */
@Service
public class WorkingCapitalCreditAllocationsValidator {

    public void validate(final List<WorkingCapitalCreditAllocationRequest> requests) {
        if (requests == null) {
            return;
        }
        for (final WorkingCapitalCreditAllocationRequest request : requests) {
            if (request.transactionType() == null) {
                raiseValidationError("wc-credit-allocation.with.not.valid.transaction.type",
                        "Credit allocation was provided with a not valid transaction type. Supported values: "
                                + Arrays.toString(CreditAllocationTransactionType.values()));
            }
        }
        if (requests.stream().map(WorkingCapitalCreditAllocationRequest::transactionType).distinct().count() != requests.size()) {
            raiseValidationError("wc-credit-allocation.with.duplicate.transaction.type",
                    "The same transaction type must be provided only once");
        }
        for (final WorkingCapitalCreditAllocationRequest request : requests) {
            validateAllocationStrategy(request);
        }
    }

    public void validatePairOfOrderAndAllocationType(final List<Pair<Integer, AllocationType>> rules) {
        final int expectedCount = WorkingCapitalCreditAllocations.SUPPORTED_ALLOCATION_TYPES.size();
        if (rules.stream().anyMatch(pair -> pair.getRight() == AllocationType.INTEREST)) {
            raiseValidationError("wc-credit-allocation.interest.not.supported",
                    "Working capital loans have no interest: INTEREST is not a valid credit allocation rule. Supported values: "
                            + WorkingCapitalCreditAllocations.supportedAllocationTypeNames());
        }
        if (rules.stream().anyMatch(pair -> pair.getRight() == null)) {
            raiseValidationError("wc-credit-allocation.invalid.allocation.type",
                    "One or more credit allocation rules are invalid or not recognized. Supported values: "
                            + WorkingCapitalCreditAllocations.supportedAllocationTypeNames());
        }
        if (rules.size() != expectedCount) {
            raiseValidationError("wc-credit-allocation-order.must.contain." + expectedCount + ".entries",
                    "Each provided credit allocation must contain exactly " + expectedCount + " allocation rules, but " + rules.size()
                            + " were provided");
        }
        if (rules.stream().map(Pair::getRight).distinct().count() != expectedCount) {
            raiseValidationError("wc-credit-allocation.must.not.have.duplicate.allocation.rule",
                    "The list of provided credit allocation rules must not contain any duplicates");
        }
        if (!Arrays.equals(IntStream.rangeClosed(1, expectedCount).boxed().toArray(), rules.stream().map(Pair::getLeft).toArray())) {
            raiseValidationError("wc-credit-allocation.invalid.order", "The provided orders must be between 1 and " + expectedCount);
        }
    }

    private void validateAllocationStrategy(final WorkingCapitalCreditAllocationRequest request) {
        final CreditAllocationStrategy strategy = request.allocationStrategy();
        switch (strategy) {
            case RULE_BASED -> {
                if (!request.creditAllocationOrderProvided()) {
                    raiseValidationError("wc-credit-allocation.rule_based.must.contain.credit_allocation_order",
                            "Credit allocation with '" + strategy + "' strategy must contain creditAllocationOrder");
                }
            }
            case PRINCIPAL_ONLY -> {
                if (request.creditAllocationOrderProvided()) {
                    raiseValidationError("wc-credit-allocation.credit_allocation_order.must.not.be.provided.for.strategy",
                            "Credit allocation with '" + strategy + "' strategy must not contain creditAllocationOrder");
                }
            }
            case null -> raiseValidationError("wc-credit-allocation.with.not.valid.credit.allocation.strategy",
                    "Credit allocation was provided with a not valid credit allocation strategy. Supported values: "
                            + Arrays.toString(CreditAllocationStrategy.values()));
        }
    }

    public void raiseValidationError(final String globalisationMessageCode, final String msg) {
        throw new PlatformApiDataValidationException(List.of(ApiParameterError.generalError(globalisationMessageCode, msg)));
    }
}
