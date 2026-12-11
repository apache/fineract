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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.Test;

class WorkingCapitalCreditAllocationDataValidatorTest {

    private final WorkingCapitalCreditAllocationDataValidator validator = new WorkingCapitalCreditAllocationDataValidator(
            new FromJsonHelper());

    @Test
    void acceptsAValidRule() {
        assertThat(validate("{\"creditAllocation\":[{\"transactionType\":\"CHARGEBACK\",\"creditAllocationStrategy\":\"RULE_BASED\","
                + "\"creditAllocationOrder\":[{\"creditAllocationRule\":\"PENALTY\",\"order\":1}]}]}")).isEmpty();
    }

    @Test
    void ignoresAnAbsentOrNullParameter() {
        assertThat(validate("{}")).isEmpty();
        assertThat(validate("{\"creditAllocation\":null}")).isEmpty();
    }

    @Test
    void rejectsANonArrayParameter() {
        assertThat(validate("{\"creditAllocation\":{\"transactionType\":\"CHARGEBACK\"}}")).extracting(ApiParameterError::getParameterName)
                .containsExactly("creditAllocation");
    }

    @Test
    void rejectsAMissingTransactionType() {
        assertThat(validate("{\"creditAllocation\":[{\"creditAllocationStrategy\":\"PRINCIPAL_ONLY\"}]}"))
                .extracting(ApiParameterError::getParameterName).containsExactly("creditAllocation.transactionType");
    }

    @Test
    void rejectsANonArrayOrder() {
        assertThat(validate("{\"creditAllocation\":[{\"transactionType\":\"CHARGEBACK\",\"creditAllocationOrder\":\"PENALTY\"}]}"))
                .extracting(ApiParameterError::getParameterName).containsExactly("creditAllocation.creditAllocationOrder");
    }

    @Test
    void rejectsAnOrderEntryWithoutRuleOrOrder() {
        assertThat(validate("{\"creditAllocation\":[{\"transactionType\":\"CHARGEBACK\",\"creditAllocationOrder\":[{}]}]}"))
                .extracting(ApiParameterError::getParameterName).containsExactlyInAnyOrder(
                        "creditAllocation.creditAllocationOrder.creditAllocationRule", "creditAllocation.creditAllocationOrder.order");
    }

    @Test
    void rejectsUnsupportedNestedParameters() {
        assertThrows(UnsupportedParameterException.class,
                () -> validate("{\"creditAllocation\":[{\"transactionType\":\"CHARGEBACK\",\"paymentAllocationOrder\":[]}]}"));
        assertThrows(UnsupportedParameterException.class, () -> validate(
                "{\"creditAllocation\":[{\"transactionType\":\"CHARGEBACK\",\"creditAllocationOrder\":[{\"paymentAllocationRule\":\"FEE\"}]}]}"));
    }

    private List<ApiParameterError> validate(final String json) {
        final List<ApiParameterError> errors = new ArrayList<>();
        validator.validate(JsonParser.parseString(json), new DataValidatorBuilder(errors).resource("test"));
        return errors;
    }
}
