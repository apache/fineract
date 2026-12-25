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
package org.apache.fineract.portfolio.shareproducts.serialization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonObject;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProduct;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ShareProductDataSerializerTest {

    private static final String VALID_REQUEST = """
            {
              "name": "Member Shares",
              "shortName": "MSHR",
              "totalShares": 1000,
              "currencyCode": "USD",
              "digitsAfterDecimal": 2,
              "unitPrice": 10,
              "nominalShares": 1,
              "accountingRule": 1,
              "locale": "en"
            }
            """;

    private final FromJsonHelper jsonHelper = new FromJsonHelper();
    private final ShareProductDataSerializer serializer = new ShareProductDataSerializer(jsonHelper, null, null);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 1, 1))));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void createsShareProductWithoutDescription() {
        assertNotNull(serializer.validateAndCreate(command(VALID_REQUEST)));
    }

    @Test
    void rejectsDescriptionOver500CharactersOnCreate() {
        assertDescriptionTooLong(assertThrows(PlatformApiDataValidationException.class,
                () -> serializer.validateAndCreate(command(createRequestWithDescription("x".repeat(501))))));
    }

    @Test
    void rejectsDescriptionOver500CharactersOnUpdate() {
        ShareProduct product = serializer.validateAndCreate(command(createRequestWithDescription("Original")));
        JsonCommand update = command(updateDescription("\"" + "x".repeat(501) + "\""));

        assertDescriptionTooLong(
                assertThrows(PlatformApiDataValidationException.class, () -> serializer.validateAndUpdate(update, product)));
    }

    @Test
    void clearsDescriptionWhenUpdateExplicitlyProvidesNull() {
        ShareProduct product = serializer.validateAndCreate(command(createRequestWithDescription("Original")));
        JsonCommand update = command(updateDescription("null"));
        Map<String, Object> expectedChanges = new HashMap<>();
        expectedChanges.put("description", null);

        assertEquals(expectedChanges, serializer.validateAndUpdate(update, product));
        assertEquals(Map.of(), serializer.validateAndUpdate(update, product));
    }

    private JsonCommand command(String json) {
        return JsonCommand.from(json, jsonHelper.parse(json), jsonHelper, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null);
    }

    private String createRequestWithDescription(String description) {
        JsonObject request = jsonHelper.parse(VALID_REQUEST).getAsJsonObject();
        request.addProperty("description", description);
        return request.toString();
    }

    private static String updateDescription(String jsonValue) {
        return "{\"locale\": \"en\", \"description\": " + jsonValue + "}";
    }

    private static void assertDescriptionTooLong(PlatformApiDataValidationException exception) {
        assertEquals(1, exception.getErrors().size());
        assertEquals("validation.msg.sharesproduct.description.exceeds.max.length",
                exception.getErrors().getFirst().getUserMessageGlobalisationCode());
    }
}
