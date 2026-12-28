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
package org.apache.fineract.portfolio.shareproducts.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.UriInfo;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.jersey.JacksonWireFormatCharacterizationTest;
import org.apache.fineract.infrastructure.core.jersey.serializer.JacksonLocalDateBeanSerializerModifier;
import org.apache.fineract.infrastructure.core.jersey.serializer.legacy.JsonLocalDateArrayFormat;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.portfolio.charge.data.ChargeData;
import org.apache.fineract.portfolio.products.api.ProductsApiResource;
import org.junit.jupiter.api.Test;

class ProductDataJsonFormatTest {

    private final ObjectMapper jackson = JacksonWireFormatCharacterizationTest.webObjectMapper();
    private final Gson gson = GoogleGsonSerializerHelper.createSimpleGson();

    @Test
    void matchesGson() throws Exception {
        final ShareProductData data = ShareProductData.generic(1L, "Share Product", "SP", 1000L);

        assertSameAsGson(data);
    }

    @Test
    void chargesOmitOverdueInstallmentChargeAndMatchGson() throws Exception {
        final ChargeData charge = ChargeData.builder().id(1L).name("Fee")
                .chargeTimeType(new EnumOptionData(1L, "chargeTimeType.disbursement", "Disbursement")).amount(BigDecimal.TEN).build();
        final ShareProductData base = ShareProductData.generic(1L, "Share Product", "SP", 1000L);
        final Field chargesField = ShareProductData.class.getDeclaredField("charges");
        chargesField.setAccessible(true);
        chargesField.set(base, List.of(charge));
        final ShareProductData data = ShareProductData.template(base, null, List.of(charge), null, null, null);

        final JsonNode node = json(data);
        assertThat(node.get("charges").get(0).has("overdueInstallmentCharge")).isFalse();
        assertThat(node.get("chargeOptions").get(0).has("overdueInstallmentCharge")).isFalse();
        assertSameAsGson(data);
    }

    @Test
    void retrieveProductHasJsonLocalDateArrayFormat() throws Exception {
        final Method method = ProductsApiResource.class.getMethod("retrieveProduct", Long.class, String.class, UriInfo.class,
                ContainerRequestContext.class);
        assertThat(method.isAnnotationPresent(JsonLocalDateArrayFormat.class)).isTrue();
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
