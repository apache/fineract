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
package org.apache.fineract.infrastructure.dataqueries.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.CommandProcessingSubResourceResult;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.jersey.JerseyJacksonConverterConfig;
import org.apache.fineract.infrastructure.core.jersey.converter.ExternalIdJsonConverter;
import org.apache.fineract.infrastructure.core.jersey.converter.LocalDateJsonConverter;
import org.apache.fineract.infrastructure.core.jersey.converter.LocalDateTimeJsonConverter;
import org.apache.fineract.infrastructure.core.serialization.ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson;
import org.junit.jupiter.api.Test;

class DatatableWriteResponseMapperTest {

    private final ObjectMapper server = new JerseyJacksonConverterConfig().objectMapper(List.of(), List.of(),
            List.of(new LocalDateJsonConverter(), new LocalDateTimeJsonConverter(), new ExternalIdJsonConverter()));
    private final ObjectMapper reader = new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private final ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson gson = new ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson();

    private void assertSameAsGson(final CommandProcessingResult result) throws Exception {
        final String actual = server.writeValueAsString(DatatableWriteResponseMapper.toResponse(result));
        assertThat(reader.readTree(actual)).isEqualTo(reader.readTree(gson.serialize(result)));
    }

    private static CommandProcessingResult withChanges(final Map<String, Object> changes) {
        return new CommandProcessingResultBuilder().withCommandId(1L).withEntityId(2L).withOfficeId(3L).withLoanId(4L).with(changes)
                .build();
    }

    @Test
    void everyChangedValueTypeMatchesGson() throws Exception {
        final Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("string", "a\\b\n\"c\"");
        changes.put("integer", 6);
        changes.put("decimal", new BigDecimal("12.50"));
        changes.put("boolean", true);
        changes.put("date", LocalDate.of(2012, 10, 1));
        changes.put("datetime", LocalDateTime.of(2012, 10, 1, 9, 5, 0));
        changes.put("cleared", null);
        final CommandProcessingResult result = withChanges(changes);

        assertSameAsGson(result);
        assertThat(server.writeValueAsString(DatatableWriteResponseMapper.toResponse(result))).contains("\"decimal\":12.50",
                "\"datetime\":[2012,10,1,9,5,0]");
    }

    @Test
    void emptyChangesStayAnEmptyObject() throws Exception {
        final CommandProcessingResult result = withChanges(new LinkedHashMap<>());

        assertSameAsGson(result);
        assertThat(server.writeValueAsString(DatatableWriteResponseMapper.toResponse(result))).contains("\"changes\":{}");
    }

    @Test
    void resultWithoutChangesMatchesGson() throws Exception {
        assertSameAsGson(new CommandProcessingResultBuilder().withCommandId(1L).withEntityId(2L).withClientId(3L).build());
    }

    @Test
    void everyResultFieldIsMapped() {
        final CommandProcessingSubResourceResult subResource = mock(CommandProcessingSubResourceResult.class);
        when(subResource.resourceId()).thenReturn(8L);
        when(subResource.resourceExternalId()).thenReturn(new ExternalId("sub-resource"));

        // every argument is non-null, because the mapper skips null values
        final CommandProcessingResult result = CommandProcessingResult.fromDetails(1L, 2L, 3L, 4L, 5L, 6L, "identifier", 7L, 9L, 10L,
                Map.of("key", "value"), "transaction", Map.of("column", "value"), 11L, true, 8L, new ExternalId("resource"),
                new ExternalId("sub-resource"), new ExternalId("loan"), List.of(subResource));

        // the class's instance fields are the expected response keys
        final List<String> fields = Arrays.stream(CommandProcessingResult.class.getDeclaredFields())
                .filter(field -> !Modifier.isStatic(field.getModifiers())).map(Field::getName).toList();

        assertThat(DatatableWriteResponseMapper.toResponse(result).keySet()).containsExactlyInAnyOrderElementsOf(fields);
    }
}
