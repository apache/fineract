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

import com.google.common.base.Enums;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.tuple.Pair;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.WorkingCapitalLoanProductConstants;
import org.springframework.stereotype.Service;

/**
 * Parses and validates the {@code creditAllocation} parameter of working capital loan products and loans, in the same
 * JSON shape as progressive loan products ({@code CreditAllocationsJsonParser}).
 */
@Service
@RequiredArgsConstructor
public class WorkingCapitalCreditAllocationsJsonParser {

    private final WorkingCapitalCreditAllocationsValidator validator;

    /**
     * Returns the rules of the {@code creditAllocation} parameter: null when the parameter is absent or null, an empty
     * list when it is an empty array.
     */
    public List<WorkingCapitalLoanProductCreditAllocationRule> assembleCreditAllocationRules(final JsonCommand command) {
        final JsonElement request = command.parsedJson();
        final JsonElement element = request != null && request.isJsonObject()
                ? request.getAsJsonObject().get(WorkingCapitalLoanProductConstants.creditAllocationParamName)
                : null;
        final JsonArray creditAllocation = asJsonArrayOrNull(element);
        if (creditAllocation == null) {
            return null;
        }
        final List<WorkingCapitalCreditAllocationRequest> requests = creditAllocation.asList().stream()
                .map(json -> parseRequest(json.getAsJsonObject().asMap())).toList();
        validator.validate(requests);
        return requests.stream().map(WorkingCapitalCreditAllocationRequest::toProductRule).toList();
    }

    private WorkingCapitalCreditAllocationRequest parseRequest(final Map<String, JsonElement> map) {
        final CreditAllocationStrategy allocationStrategy = getAllocationStrategy(map);
        final JsonArray creditAllocationOrder = asJsonArrayOrNull(map.get("creditAllocationOrder"));
        final boolean creditAllocationOrderProvided = creditAllocationOrder != null && !creditAllocationOrder.isEmpty();
        // The strategy and order combination is checked by the validator.
        final List<AllocationType> allocationTypes = CreditAllocationStrategy.RULE_BASED.equals(allocationStrategy)
                && creditAllocationOrderProvided ? getAllocationTypes(creditAllocationOrder) : List.of();
        return new WorkingCapitalCreditAllocationRequest(getTransactionType(map), allocationStrategy, allocationTypes,
                creditAllocationOrderProvided);
    }

    /**
     * Returns the requested strategy, {@link CreditAllocationStrategy#RULE_BASED} when none was sent (as for
     * progressive loan products), or null when the value is not a valid strategy. The validator rejects null.
     */
    private CreditAllocationStrategy getAllocationStrategy(final Map<String, JsonElement> map) {
        final JsonElement element = map.get("creditAllocationStrategy");
        if (element == null || element.isJsonNull()) {
            return CreditAllocationStrategy.RULE_BASED;
        }
        if (!element.isJsonPrimitive()) {
            return null;
        }
        return Enums.getIfPresent(CreditAllocationStrategy.class, element.getAsString()).orNull();
    }

    private CreditAllocationTransactionType getTransactionType(final Map<String, JsonElement> map) {
        final String transactionType = asStringOrNull(map.get("transactionType"));
        return transactionType == null ? null : Enums.getIfPresent(CreditAllocationTransactionType.class, transactionType).orNull();
    }

    private List<AllocationType> getAllocationTypes(final JsonArray allocationOrder) {
        final List<Pair<Integer, AllocationType>> parsed = allocationOrder.asList().stream().map(json -> {
            final Map<String, JsonElement> map = json.getAsJsonObject().asMap();
            final String creditAllocationRule = asStringOrNull(map.get("creditAllocationRule"));
            final AllocationType allocationType = creditAllocationRule == null ? null
                    : Enums.getIfPresent(AllocationType.class, creditAllocationRule).orNull();
            return Pair.of(asIntegerOrNull(map.get("order")), allocationType);
        }).toList();
        if (parsed.stream().anyMatch(pair -> pair.getLeft() == null)) {
            validator.raiseValidationError("wc-credit-allocation-order.order.required",
                    "Each creditAllocationOrder entry must have an 'order' field.");
        }
        final List<Pair<Integer, AllocationType>> sorted = parsed.stream().sorted(Comparator.comparing(Pair::getLeft)).toList();
        validator.validatePairOfOrderAndAllocationType(sorted);
        return sorted.stream().map(Pair::getRight).toList();
    }

    private Integer asIntegerOrNull(final JsonElement element) {
        if (element != null && !element.isJsonNull() && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            return element.getAsInt();
        }
        return null;
    }

    private String asStringOrNull(final JsonElement element) {
        if (element != null && !element.isJsonNull() && element.isJsonPrimitive()) {
            return element.getAsString();
        }
        return null;
    }

    private JsonArray asJsonArrayOrNull(final JsonElement element) {
        if (element != null && !element.isJsonNull() && element.isJsonArray()) {
            return element.getAsJsonArray();
        }
        return null;
    }
}
