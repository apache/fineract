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
package org.apache.fineract.portfolio.workingcapitalloanproduct.serialization;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.workingcapitalloanproduct.WorkingCapitalLoanProductConstants;
import org.springframework.stereotype.Component;

/**
 * Validates the JSON structure of {@code creditAllocation} (transactionType, creditAllocationStrategy and
 * creditAllocationOrder with creditAllocationRule and order). Used by both product and loan application validators. The
 * business rules are checked by {@code WorkingCapitalCreditAllocationsJsonParser}.
 */
@Component
@RequiredArgsConstructor
public class WorkingCapitalCreditAllocationDataValidator {

    private static final Set<String> SUPPORTED_CREDIT_ALLOCATION_RULE_PARAMS = Set.of("transactionType", "creditAllocationStrategy",
            "creditAllocationOrder");
    private static final Set<String> SUPPORTED_CREDIT_ALLOCATION_ORDER_PARAMS = Set.of("creditAllocationRule", "order");

    private final FromJsonHelper fromApiJsonHelper;

    public void validate(final JsonElement element, final DataValidatorBuilder baseDataValidator) {
        if (element == null || !element.isJsonObject()) {
            return;
        }
        final String paramName = WorkingCapitalLoanProductConstants.creditAllocationParamName;
        final JsonElement creditAllocationElement = element.getAsJsonObject().get(paramName);
        if (creditAllocationElement == null || creditAllocationElement.isJsonNull()) {
            return;
        }
        if (!creditAllocationElement.isJsonArray()) {
            baseDataValidator.reset().parameter(paramName).failWithCode("must.be.array", "creditAllocation must be an array");
            return;
        }
        final String orderParamPath = paramName + ".creditAllocationOrder";
        for (final JsonElement ruleEl : creditAllocationElement.getAsJsonArray()) {
            if (ruleEl == null || !ruleEl.isJsonObject()) {
                baseDataValidator.reset().parameter(paramName).failWithCode("entry.must.be.object",
                        "Each creditAllocation entry must be an object");
                continue;
            }
            final JsonObject rule = ruleEl.getAsJsonObject();
            fromApiJsonHelper.checkForUnsupportedNestedParameters(paramName, rule, SUPPORTED_CREDIT_ALLOCATION_RULE_PARAMS);
            final String transactionType = fromApiJsonHelper.extractStringNamed("transactionType", rule);
            baseDataValidator.reset().parameter(paramName + ".transactionType").value(transactionType).notBlank();
            final JsonElement orderEl = rule.get("creditAllocationOrder");
            if (orderEl == null || orderEl.isJsonNull()) {
                continue;
            }
            if (!orderEl.isJsonArray()) {
                baseDataValidator.reset().parameter(orderParamPath).failWithCode("must.be.array", "creditAllocationOrder must be an array");
                continue;
            }
            for (final JsonElement orderItemEl : orderEl.getAsJsonArray()) {
                if (orderItemEl == null || !orderItemEl.isJsonObject()) {
                    baseDataValidator.reset().parameter(orderParamPath).failWithCode("entry.must.be.object",
                            "Each creditAllocationOrder entry must be an object");
                    continue;
                }
                final JsonObject orderItem = orderItemEl.getAsJsonObject();
                fromApiJsonHelper.checkForUnsupportedNestedParameters(orderParamPath, orderItem, SUPPORTED_CREDIT_ALLOCATION_ORDER_PARAMS);
                final String creditAllocationRule = fromApiJsonHelper.extractStringNamed("creditAllocationRule", orderItem);
                baseDataValidator.reset().parameter(orderParamPath + ".creditAllocationRule").value(creditAllocationRule).notBlank();
                final Integer order = fromApiJsonHelper.extractIntegerNamed("order", orderItem, Locale.getDefault());
                baseDataValidator.reset().parameter(orderParamPath + ".order").value(order).notNull();
            }
        }
    }
}
