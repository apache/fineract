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
package org.apache.fineract.portfolio.charge.validation;

import org.apache.fineract.portfolio.charge.domain.ChargeAppliesTo;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.charge.exception.ChargeDueAtDisbursementCannotBePenaltyException;
import org.apache.fineract.portfolio.charge.exception.ChargeMustBePenaltyException;

/**
 * Checks the loan charge penalty rules on create and update that bean validation does not cover:
 * <ul>
 * <li>a loan charge due at disbursement or tranche disbursement cannot be a penalty;</li>
 * <li>a loan charge due for an overdue installment must be a penalty.</li>
 * </ul>
 * <p>
 * These rules are not bean validation constraints because they report a 403
 * ({@link ChargeDueAtDisbursementCannotBePenaltyException}, {@link ChargeMustBePenaltyException}) rather than a 400.
 */
public final class ChargeDefinitionValidator {

    private ChargeDefinitionValidator() {}

    public static void validatePenaltyRules(final String name, final ChargeAppliesTo chargeAppliesTo, final ChargeTimeType chargeTime,
            final boolean penalty) {
        if (chargeAppliesTo.isLoanCharge()) {
            if (penalty && (chargeTime.isTimeOfDisbursement() || chargeTime.isTrancheDisbursement())) {
                throw new ChargeDueAtDisbursementCannotBePenaltyException(name);
            }
            if (!penalty && chargeTime.isOverdueInstallment()) {
                throw new ChargeMustBePenaltyException(name);
            }
        }
    }
}