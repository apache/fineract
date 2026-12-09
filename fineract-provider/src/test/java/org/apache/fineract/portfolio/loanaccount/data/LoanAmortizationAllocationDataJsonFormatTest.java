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
package org.apache.fineract.portfolio.loanaccount.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.apache.fineract.infrastructure.core.jersey.JacksonWireFormatCharacterizationTest;
import org.apache.fineract.infrastructure.core.jersey.serializer.JacksonLocalDateBeanSerializerModifier;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.junit.jupiter.api.Test;

class LoanAmortizationAllocationDataJsonFormatTest {

    private static final LocalDate TRANSACTION_DATE = LocalDate.of(2026, 12, 4);

    private final ObjectMapper jackson = JacksonWireFormatCharacterizationTest.webObjectMapper();
    private final Gson gson = GoogleGsonSerializerHelper.createSimpleGson();

    @Test
    void matchesGson() throws Exception {
        final LoanAmortizationAllocationData data = LoanAmortizationAllocationData.builder().loanId(1L).baseLoanTransactionId(2L)
                .baseLoanTransactionDate(TRANSACTION_DATE).baseLoanTransactionAmount(new BigDecimal("1000.00"))
                .unrecognizedAmount(new BigDecimal("50.00")).chargedOffAmount(new BigDecimal("10.00"))
                .adjustmentAmount(new BigDecimal("5.00"))
                .amortizationMappings(java.util.List.of(LoanAmortizationAllocationData.AmortizationMappingData.builder()
                        .amortizationLoanTransactionId(3L).date(LocalDate.of(2026, 12, 5)).amount(new BigDecimal("20.00")).build()))
                .build();

        final JsonNode written = json(data);

        assertThat(written.get("baseLoanTransactionDate").toString()).isEqualTo("[2026,12,4]");
        assertSameAsGson(data);
    }

    private String write(final Object value) throws Exception {
        return JacksonLocalDateBeanSerializerModifier.withLocalDateArrayFormat(() -> jackson.writeValueAsString(value));
    }

    private JsonNode json(final Object value) throws Exception {
        return jackson.readTree(write(value));
    }

    private void assertSameAsGson(final Object value) throws Exception {
        final JsonNode fromGson = jackson.readTree(gson.toJson(value));
        final JsonNode fromJackson = json(value);
        assertEquals(fromGson, fromJackson, () -> "GSON wrote " + fromGson + ", Jackson writes " + fromJackson);
    }
}
