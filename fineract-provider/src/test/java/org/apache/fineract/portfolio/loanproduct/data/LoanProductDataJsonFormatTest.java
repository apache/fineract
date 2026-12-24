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
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.accounting.producttoaccountmapping.data.ChargeToGLAccountMapper;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.jersey.JacksonWireFormatCharacterizationTest;
import org.apache.fineract.infrastructure.core.jersey.serializer.JacksonLocalDateBeanSerializerModifier;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.portfolio.charge.data.ChargeData;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductConfigurableAttributes;
import org.junit.jupiter.api.Test;

class LoanProductDataJsonFormatTest {

    private final ObjectMapper jackson = JacksonWireFormatCharacterizationTest.webObjectMapper();
    private final Gson gson = GoogleGsonSerializerHelper.createSimpleGson();

    @Test
    void defaultsMatchGson() throws Exception {
        final LoanProductData data = LoanProductData.sensibleDefaultsForNewLoanProductCreation();

        final JsonNode node = json(data);

        assertThat(node.has("isEqualAmortization")).isTrue();
        assertThat(node.has("isRatesEnabled")).isTrue();
        assertThat(node.has("isInterestRecalculationEnabled")).isTrue();
        assertThat(node.has("isLinkedToFloatingInterestRates")).isTrue();
        assertThat(node.has("isFloatingInterestRateCalculationAllowed")).isTrue();
        assertSameAsGson(data);
    }

    @Test
    void interestRecalculationDataMatchesGson() throws Exception {
        final EnumOptionData option = new EnumOptionData(1L, "option.code", "Option");
        final LoanProductInterestRecalculationData recalculation = new LoanProductInterestRecalculationData(1L, 2L, option, option, option,
                1, option, option, 15, option, 1, option, option, 15, true, false, option, true, Boolean.FALSE);

        final JsonNode node = json(recalculation);

        assertThat(node.has("isArrearsBasedOnOriginalSchedule")).isTrue();
        assertThat(node.has("isCompoundingToBePostedAsTransaction")).isTrue();
        assertSameAsGson(recalculation);
    }

    @Test
    void configurableAttributesBorrowerCycleAndChargesMatchGson() throws Exception {
        final LoanProductConfigurableAttributes configurableAttributes = new LoanProductConfigurableAttributes(true, false, true, false,
                true, false, true, false);
        final JsonNode attributesNode = json(configurableAttributes);
        assertThat(attributesNode.has("amortizationType")).isTrue();
        assertThat(attributesNode.has("amortizationBoolean")).isFalse();
        assertSameAsGson(configurableAttributes);

        final EnumOptionData paramType = new EnumOptionData(1L, "principal", "Principal");
        final EnumOptionData valueConditionType = new EnumOptionData(1L, "equal", "Equal");
        final LoanProductBorrowerCycleVariationData variation = new LoanProductBorrowerCycleVariationData(1L, 1, paramType,
                valueConditionType, BigDecimal.TEN, BigDecimal.ONE, BigDecimal.valueOf(100));
        assertSameAsGson(variation);

        final ChargeData charge = ChargeData.builder().id(1L).name("Fee")
                .chargeTimeType(new EnumOptionData(1L, "chargeTimeType.disbursement", "Disbursement")).amount(BigDecimal.TEN).build();
        final JsonNode chargeNode = json(charge);
        assertThat(chargeNode.has("overdueInstallmentCharge")).isTrue();

        final ChargeToGLAccountMapper chargeMapping = new ChargeToGLAccountMapper().setCharge(charge);
        final LoanProductData productWithCharges = LoanProductData.sensibleDefaultsForNewLoanProductCreation();
        setField(productWithCharges, "charges", List.of(charge));
        setField(productWithCharges, "chargeOptions", List.of(charge));
        setField(productWithCharges, "penaltyOptions", List.of(charge));
        setField(productWithCharges, "feeToIncomeAccountMappings", List.of(chargeMapping));
        setField(productWithCharges, "penaltyToIncomeAccountMappings", List.of(chargeMapping));

        final JsonNode productNode = json(productWithCharges);
        assertThat(productNode.get("charges").get(0).has("overdueInstallmentCharge")).isFalse();
        assertThat(productNode.get("chargeOptions").get(0).has("overdueInstallmentCharge")).isFalse();
        assertThat(productNode.get("penaltyOptions").get(0).has("overdueInstallmentCharge")).isFalse();
        assertThat(productNode.get("feeToIncomeAccountMappings").get(0).get("charge").has("overdueInstallmentCharge")).isFalse();
        assertThat(productNode.get("penaltyToIncomeAccountMappings").get(0).get("charge").has("overdueInstallmentCharge")).isFalse();
        assertSameAsGson(productWithCharges);
    }

    private static void setField(final Object target, final String name, final Object value) throws Exception {
        final Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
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
