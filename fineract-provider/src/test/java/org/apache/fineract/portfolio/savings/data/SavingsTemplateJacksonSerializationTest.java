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

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.jersey.serializer.legacy.JacksonLocalDateArrayModule;
import org.junit.jupiter.api.Test;

// The templates have no charge time type or transaction type, so the computed is*() getters Jackson calls must handle null
class SavingsTemplateJacksonSerializationTest {

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule())
            .registerModule(new JacksonLocalDateArrayModule()).disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void serializesTheSavingsAccountChargeTemplate() throws Exception {
        assertThat(objectMapper.writeValueAsString(SavingsAccountChargeData.template(List.of()))).contains("\"savingsActivation\":false");
    }

    @Test
    void serializesTheSavingsAccountTransactionTemplate() throws Exception {
        final SavingsAccountTransactionData template = SavingsAccountTransactionData
                .templateOnTop(SavingsAccountTransactionData.template(1L, "000000001", LocalDate.of(2026, 1, 2), null), List.of());

        assertThat(objectMapper.writeValueAsString(template)).contains("\"accountId\":1").contains("\"chargeTransaction\":false");
    }
}
