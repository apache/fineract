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
package org.apache.fineract.portfolio.delinquency.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.apache.fineract.infrastructure.core.jersey.JacksonWireFormatCharacterizationTest;
import org.apache.fineract.infrastructure.core.jersey.serializer.JacksonLocalDateBeanSerializerModifier;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyAction;
import org.apache.fineract.portfolio.delinquency.domain.LoanDelinquencyAction;
import org.apache.fineract.portfolio.delinquency.validator.LoanDelinquencyActionData;
import org.junit.jupiter.api.Test;

/**
 * The loan delinquency tag history and delinquency action resources used to write these objects with GSON. They now
 * return them typed, so Jersey's Jackson mapper writes them, with the dates as arrays through
 * {@code @JsonLocalDateArrayFormat}, which {@link JacksonLocalDateBeanSerializerModifier#withLocalDateArrayFormat}
 * stands in for here. Each test compares the two, so the JSON the clients get stays the same.
 */
class LoanDelinquencyDataJsonFormatTest {

    private static final LocalDate ADDED = LocalDate.of(2026, 3, 4);
    private static final LocalDate LIFTED = LocalDate.of(2026, 4, 15);
    private static final OffsetDateTime CREATED = OffsetDateTime.of(2026, 3, 5, 9, 7, 3, 123_456_000, ZoneOffset.UTC);
    private static final OffsetDateTime MODIFIED = OffsetDateTime.of(2026, 3, 6, 18, 0, 0, 0, ZoneOffset.ofHours(2));

    private final ObjectMapper jackson = JacksonWireFormatCharacterizationTest.webObjectMapper();
    private final Gson gson = GoogleGsonSerializerHelper.createSimpleGson();

    @Test
    void tagHistoryMatchesGson() throws Exception {
        final List<LoanDelinquencyTagHistoryData> history = List.of(
                new LoanDelinquencyTagHistoryData(2L, 7L, new DelinquencyRangeData(4L, "RANGE_30", 30, 59), ADDED, LIFTED),
                new LoanDelinquencyTagHistoryData(3L, 7L, new DelinquencyRangeData(5L, "RANGE_60+", 60, null), LIFTED, null));

        final String written = write(history);

        assertThat(written).isEqualTo("[{\"id\":2,\"loanId\":7,\"delinquencyRange\":{\"id\":4,\"classification\":\"RANGE_30\","
                + "\"minimumAgeDays\":30,\"maximumAgeDays\":59},\"addedOnDate\":[2026,3,4],\"liftedOnDate\":[2026,4,15]},"
                + "{\"id\":3,\"loanId\":7,\"delinquencyRange\":{\"id\":5,\"classification\":\"RANGE_60+\",\"minimumAgeDays\":60},"
                + "\"addedOnDate\":[2026,4,15]}]");
        assertSameAsGson(history, written);
    }

    @Test
    void emptyTagHistoryMatchesGson() throws Exception {
        assertSameAsGson(List.of(), write(List.of()));
    }

    @Test
    void delinquencyActionsMatchGson() throws Exception {
        final LoanDelinquencyActionData pause = action(11L, DelinquencyAction.PAUSE, ADDED, LIFTED);
        pause.setCreatedById(1L);
        pause.setCreatedOn(CREATED);
        pause.setUpdatedById(1L);
        pause.setLastModifiedOn(MODIFIED);
        final LoanDelinquencyActionData resume = action(12L, DelinquencyAction.RESUME, LIFTED, null);
        resume.setCreatedOn(CREATED);
        resume.setLastModifiedOn(CREATED);
        final List<LoanDelinquencyActionData> actions = List.of(pause, resume);

        final String written = write(actions);

        assertThat(written).isEqualTo("[{\"id\":11,\"action\":\"PAUSE\",\"startDate\":[2026,3,4],\"endDate\":[2026,4,15],"
                + "\"createdById\":1,\"createdOn\":\"2026-03-05T09:07:03.123456Z\",\"updatedById\":1,"
                + "\"lastModifiedOn\":\"2026-03-06T18:00:00+02:00\"},"
                + "{\"id\":12,\"action\":\"RESUME\",\"startDate\":[2026,4,15],\"createdOn\":\"2026-03-05T09:07:03.123456Z\","
                + "\"lastModifiedOn\":\"2026-03-05T09:07:03.123456Z\"}]");
        assertSameAsGson(actions, written);
    }

    private static LoanDelinquencyActionData action(final Long id, final DelinquencyAction action, final LocalDate startDate,
            final LocalDate endDate) {
        final LoanDelinquencyActionData data = new LoanDelinquencyActionData(new LoanDelinquencyAction(null, action, startDate, endDate));
        data.setId(id);
        return data;
    }

    /** The response body as Jersey writes it for a resource method annotated with {@code @JsonLocalDateArrayFormat}. */
    private String write(final Object value) throws Exception {
        return JacksonLocalDateBeanSerializerModifier.withLocalDateArrayFormat(() -> jackson.writeValueAsString(value));
    }

    private void assertSameAsGson(final Object value, final String fromJackson) throws Exception {
        final String fromGson = gson.toJson(value);
        final JsonNode gsonTree = jackson.readTree(fromGson);
        final JsonNode jacksonTree = jackson.readTree(fromJackson);
        assertEquals(gsonTree, jacksonTree, () -> "GSON wrote " + fromGson + ", Jackson writes " + fromJackson);
        // the raw text also catches a reordered property, which the trees above do not
        assertEquals(fromGson, fromJackson);
    }
}
