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
package org.apache.fineract.portfolio.loanaccount.rescheduleloan.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.jersey.JacksonWireFormatCharacterizationTest;
import org.apache.fineract.infrastructure.core.jersey.serializer.JacksonLocalDateBeanSerializerModifier;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.portfolio.loanaccount.data.LoanTermVariationsData;
import org.junit.jupiter.api.Test;

class LoanRescheduleRequestDataJsonFormatTest {

    private static final LocalDate RESCHEDULE_FROM_DATE = LocalDate.of(2026, 12, 4);

    private final ObjectMapper jackson = JacksonWireFormatCharacterizationTest.webObjectMapper();
    private final Gson gson = GoogleGsonSerializerHelper.createSimpleGson();

    @Test
    void matchesGson() throws Exception {
        final LoanRescheduleRequestTimelineData timeline = new LoanRescheduleRequestTimelineData(RESCHEDULE_FROM_DATE, "admin", "Admin",
                "User", null, null, null, null, null, null, null, null);
        final LoanTermVariationsData termVariation = new LoanTermVariationsData(10L,
                new EnumOptionData(1L, "loanTermType.emiAmount", "EMI amount"), RESCHEDULE_FROM_DATE, new BigDecimal("250.00"), null, true);

        final LoanRescheduleRequestData data = LoanRescheduleRequestData.instance(1L, 2L,
                new LoanRescheduleRequestStatusEnumData(100L, "loanStatusType.submitted.and.pending.approval",
                        "Submitted and pending approval"),
                1, RESCHEDULE_FROM_DATE, CodeValueData.instance(7L, "Reason"), "comment", timeline, "Client", "000000001", 3L, Boolean.TRUE,
                List.of(), List.of(termVariation));

        final JsonNode written = json(data);

        assertThat(written.get("rescheduleFromDate").toString()).isEqualTo("[2026,12,4]");
        assertThat(written.get("timeline").get("submittedOnDate").toString()).isEqualTo("[2026,12,4]");
        assertThat(written.get("loanTermVariationsData").get(0).get("isSpecificToInstallment").asBoolean()).isTrue();
        assertThat(written.get("loanTermVariationsData").get(0).has("termVariationType")).isFalse();
        assertThat(written.has("rescheduleReasonCodeValueId")).isFalse();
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
