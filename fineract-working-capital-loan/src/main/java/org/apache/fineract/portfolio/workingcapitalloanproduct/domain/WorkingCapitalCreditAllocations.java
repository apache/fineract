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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.portfolio.loanproduct.data.CreditAllocationData;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;

/**
 * The credit allocation values that working capital loans support, and the API shape of a stored rule. Working capital
 * loans have no interest, so {@link AllocationType#INTEREST} is not an allocation type of theirs.
 */
public final class WorkingCapitalCreditAllocations {

    public static final List<AllocationType> SUPPORTED_ALLOCATION_TYPES = List.of(AllocationType.PENALTY, AllocationType.FEE,
            AllocationType.PRINCIPAL);

    private WorkingCapitalCreditAllocations() {}

    public static List<EnumOptionData> transactionTypeOptions() {
        return CreditAllocationTransactionType.getValuesAsEnumOptionDataList();
    }

    public static List<EnumOptionData> strategyOptions() {
        return CreditAllocationStrategy.getValuesAsEnumOptionDataList();
    }

    public static List<EnumOptionData> allocationTypeOptions() {
        return SUPPORTED_ALLOCATION_TYPES.stream().map(v -> new EnumOptionData(v.getId(), v.name(), v.getHumanReadableName())).toList();
    }

    public static boolean isSupportedAllocationType(final AllocationType allocationType) {
        return SUPPORTED_ALLOCATION_TYPES.contains(allocationType);
    }

    public static String supportedAllocationTypeNames() {
        return Arrays.toString(SUPPORTED_ALLOCATION_TYPES.toArray());
    }

    public static CreditAllocationData toData(final CreditAllocationTransactionType transactionType,
            final CreditAllocationStrategy allocationStrategy, final List<AllocationType> allocationTypes) {
        final List<CreditAllocationData.CreditAllocationOrder> order = new ArrayList<>();
        if (allocationTypes != null) {
            int counter = 1;
            for (final AllocationType allocationType : allocationTypes) {
                order.add(new CreditAllocationData.CreditAllocationOrder(allocationType.name(), counter++));
            }
        }
        return new CreditAllocationData(transactionType != null ? transactionType.name() : null,
                allocationStrategy != null ? allocationStrategy.name() : null, order);
    }
}
