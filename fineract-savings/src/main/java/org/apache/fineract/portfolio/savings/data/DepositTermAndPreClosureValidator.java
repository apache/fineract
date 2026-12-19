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
package org.apache.fineract.portfolio.savings.data;

import static org.apache.fineract.portfolio.savings.DepositsApiConstants.minDepositTermParamName;
import static org.apache.fineract.portfolio.savings.DepositsApiConstants.preClosurePenalApplicableParamName;
import static org.apache.fineract.portfolio.savings.DepositsApiConstants.preClosurePenalInterestOnTypeIdParamName;
import static org.apache.fineract.portfolio.savings.DepositsApiConstants.preClosurePenalInterestParamName;

import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.portfolio.savings.domain.DepositPreClosureDetail;
import org.apache.fineract.portfolio.savings.domain.DepositTermDetail;

/**
 * Checks the deposit term and pre-closure details of a fixed or recurring deposit product or account after they have
 * been updated from a request, so that rules spanning several fields are checked against the resulting values.
 */
public final class DepositTermAndPreClosureValidator {

    private DepositTermAndPreClosureValidator() {}

    /**
     * When a pre-closure penalty applies, both the penal interest and what it applies to must be set.
     */
    public static void validatePreClosureDetail(final DepositPreClosureDetail preClosureDetail,
            final DataValidatorBuilder baseDataValidator) {
        if (!preClosureDetail.preClosurePenalApplicable()) {
            return;
        }
        if (preClosureDetail.preClosurePenalInterest() == null) {
            baseDataValidator.parameter(preClosurePenalInterestParamName).value(preClosureDetail.preClosurePenalInterest())
                    .cantBeBlankWhenParameterProvidedIs(preClosurePenalApplicableParamName, true);
        }
        if (preClosureDetail.preClosurePenalInterestOnTypeId() == null) {
            baseDataValidator.parameter(preClosurePenalInterestOnTypeIdParamName).value(preClosureDetail.preClosurePenalInterestOnTypeId())
                    .cantBeBlankWhenParameterProvidedIs(preClosurePenalApplicableParamName, true);
        }
    }

    /**
     * The minimum deposit term must not be greater than the maximum one.
     */
    public static void validateDepositTerm(final DepositTermDetail depositTermDetail, final DataValidatorBuilder baseDataValidator) {
        if (depositTermDetail.isMinDepositTermGreaterThanMaxDepositTerm()) {
            baseDataValidator.parameter(minDepositTermParamName).value(depositTermDetail.minDepositTerm())
                    .failWithCode(".greater.than.maxDepositTerm", depositTermDetail.minDepositTerm(), depositTermDetail.maxDepositTerm());
        }
    }
}
