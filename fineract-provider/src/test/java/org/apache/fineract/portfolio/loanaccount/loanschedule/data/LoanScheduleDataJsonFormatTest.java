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
package org.apache.fineract.portfolio.loanaccount.loanschedule.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.jersey.JacksonWireFormatCharacterizationTest;
import org.apache.fineract.infrastructure.core.jersey.serializer.JacksonLocalDateBeanSerializerModifier;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LoanScheduleDataJsonFormatTest {

    private static final LocalDate FROM_DATE = LocalDate.of(2026, 12, 1);
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 12, 31);

    private final ObjectMapper jackson = JacksonWireFormatCharacterizationTest.webObjectMapper();
    private final Gson gson = GoogleGsonSerializerHelper.createSimpleGson();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, FROM_DATE)));
        MoneyHelper.initializeTenantRoundingMode("default", RoundingMode.HALF_EVEN.ordinal());
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant("default");
        ThreadLocalContextUtil.reset();
    }

    @Test
    void matchesGson() throws Exception {
        final LoanSchedulePeriodData period = LoanSchedulePeriodData.repaymentOnlyPeriod(1, FROM_DATE, DUE_DATE, new BigDecimal("100.00"),
                new BigDecimal("100.00"), new BigDecimal("10.00"), new BigDecimal("5.00"), new BigDecimal("0.00"));

        final CurrencyData currency = CurrencyData.builder().code("USD").name("US Dollar").decimalPlaces(2).inMultiplesOf(0)
                .displaySymbol("$").nameCode("currency.USD").displayLabel("US Dollar ($)").build();

        final LoanScheduleData data = new LoanScheduleData(currency, List.of(period), 30, new BigDecimal("100.00"),
                new BigDecimal("100.00"), new BigDecimal("10.00"), new BigDecimal("5.00"), new BigDecimal("0.00"), new BigDecimal("0.00"),
                new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("115.00"), new BigDecimal("0.00"), new BigDecimal("0.00"),
                new BigDecimal("115.00"), new BigDecimal("100.00"), new BigDecimal("0.00"));

        final JsonNode written = json(data);

        assertThat(written.get("periods").get(0).get("fromDate").toString()).isEqualTo("[2026,12,1]");
        assertThat(written.get("periods").get(0).get("principalDisbursed")).isNull();
        assertThat(written.get("periods").get(0).get("principalDue").asInt()).isEqualTo(100);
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
