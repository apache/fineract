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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.portfolio.savings.PreClosurePenalInterestOnType;
import org.apache.fineract.portfolio.savings.SavingsPeriodFrequencyType;
import org.apache.fineract.portfolio.savings.domain.DepositPreClosureDetail;
import org.apache.fineract.portfolio.savings.domain.DepositTermDetail;
import org.junit.jupiter.api.Test;

class DepositTermAndPreClosureValidatorTest {

    private final List<ApiParameterError> errors = new ArrayList<>();
    private final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(errors).resource("fixeddepositproduct");

    @Test
    void preClosureWithoutPenaltyPasses() {
        DepositTermAndPreClosureValidator.validatePreClosureDetail(DepositPreClosureDetail.createFrom(false, null, null),
                baseDataValidator);

        assertTrue(errors.isEmpty());
    }

    @Test
    void preClosurePenaltyWithInterestAndTypePasses() {
        DepositTermAndPreClosureValidator.validatePreClosureDetail(
                DepositPreClosureDetail.createFrom(true, new BigDecimal("1.5"), PreClosurePenalInterestOnType.WHOLE_TERM),
                baseDataValidator);

        assertTrue(errors.isEmpty());
    }

    @Test
    void preClosurePenaltyWithoutInterestOrTypeIsRejected() {
        DepositTermAndPreClosureValidator.validatePreClosureDetail(DepositPreClosureDetail.createFrom(true, null, null), baseDataValidator);

        assertEquals(2, errors.size());
        assertEquals("preClosurePenalInterest", errors.get(0).getParameterName());
        assertEquals("validation.msg.fixeddepositproduct.preClosurePenalInterest.must.be.provided.when.preClosurePenalApplicable.is.true",
                errors.get(0).getUserMessageGlobalisationCode());
        assertEquals("preClosurePenalInterestOnTypeId", errors.get(1).getParameterName());
        assertEquals(
                "validation.msg.fixeddepositproduct.preClosurePenalInterestOnTypeId.must.be.provided.when.preClosurePenalApplicable.is.true",
                errors.get(1).getUserMessageGlobalisationCode());
    }

    @Test
    void preClosurePenaltyWithoutTypeIsRejected() {
        DepositTermAndPreClosureValidator.validatePreClosureDetail(DepositPreClosureDetail.createFrom(true, BigDecimal.ONE, null),
                baseDataValidator);

        assertEquals(1, errors.size());
        assertEquals("preClosurePenalInterestOnTypeId", errors.get(0).getParameterName());
    }

    @Test
    void minTermUpToMaxTermPasses() {
        DepositTermAndPreClosureValidator.validateDepositTerm(
                DepositTermDetail.createFrom(12, 12, SavingsPeriodFrequencyType.MONTHS, SavingsPeriodFrequencyType.MONTHS, null, null),
                baseDataValidator);

        assertTrue(errors.isEmpty());
    }

    @Test
    void minTermAboveMaxTermIsRejected() {
        DepositTermAndPreClosureValidator.validateDepositTerm(
                DepositTermDetail.createFrom(2, 12, SavingsPeriodFrequencyType.YEARS, SavingsPeriodFrequencyType.MONTHS, null, null),
                baseDataValidator);

        assertEquals(1, errors.size());
        assertEquals("minDepositTerm", errors.get(0).getParameterName());
        assertEquals("validation.msg.fixeddepositproduct.minDepositTerm..greater.than.maxDepositTerm",
                errors.get(0).getUserMessageGlobalisationCode());
    }
}
