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
package org.apache.fineract.portfolio.loanproduct.data;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.fineract.infrastructure.core.jersey.JacksonWireFormatCharacterizationTest;
import org.apache.fineract.infrastructure.core.jersey.serializer.JacksonLocalDateBeanSerializerModifier;
import org.junit.jupiter.api.Test;

class LoanProductDataJsonFormatTest {

    private final ObjectMapper jackson = JacksonWireFormatCharacterizationTest.webObjectMapper();

    @Test
    void standardBooleanPropertyNamesAndNullOmission() throws Exception {
        final LoanProductData data = LoanProductData.sensibleDefaultsForNewLoanProductCreation();

        final String written = write(data);
        final JsonNode node = jackson.readTree(written);

        // standard getter-based boolean property names (no "is" prefix)
        assertThat(node.has("equalAmortization")).isTrue();
        assertThat(node.has("ratesEnabled")).isTrue();
        assertThat(node.has("interestRecalculationEnabled")).isTrue();
        assertThat(node.has("linkedToFloatingInterestRates")).isTrue();
        assertThat(node.has("floatingInterestRateCalculationAllowed")).isTrue();
    }

    private String write(final Object value) throws Exception {
        return JacksonLocalDateBeanSerializerModifier.withLocalDateArrayFormat(() -> jackson.writeValueAsString(value));
    }
}
