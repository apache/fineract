/*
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
package org.apache.fineract.portfolio.collateral.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.jersey.JerseyJacksonConverterConfig;
import org.apache.fineract.infrastructure.core.serialization.CommandProcessingResultJsonSerializer;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.core.serialization.ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.portfolio.collateral.data.LoansLoanIdCollateralsRequest;
import org.apache.fineract.portfolio.collateral.data.LoansLoandIdCollateralsCollateralIdRequest;
import org.apache.fineract.portfolio.collateral.domain.LoanCollateral;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CollateralsApiResourceTest {

    private final ObjectMapper mapper = new JerseyJacksonConverterConfig().objectMapper(List.of(), List.of(), List.of());
    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    private final CollateralsApiResource resource = new CollateralsApiResource(null,
            new DefaultToApiJsonSerializer<>(new ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson(),
                    new CommandProcessingResultJsonSerializer(), new GoogleGsonSerializerHelper()),
            null, commands, null, null);

    @Test
    void createCollateralPreservesValueAndDescription() throws Exception {
        var request = mapper.readValue("""
                {"collateralTypeId":23,"value":1500.50,"description":"Blue car","locale":"en"}
                """, LoansLoanIdCollateralsRequest.class);

        resource.createCollateral(1L, request);

        JsonElement payload = commandPayload();
        assertThat(payload.getAsJsonObject().get("collateralTypeId").getAsLong()).isEqualTo(23L);
        var collateral = LoanCollateral.fromJson(null, mock(CodeValue.class), JsonCommand.fromJsonElement(1L, payload, new FromJsonHelper()));
        assertThat(collateral.toData().getValue()).isEqualByComparingTo("1500.50");
        assertThat(collateral.toData().getDescription()).isEqualTo("Blue car");
        assertThat(payload.getAsJsonObject().get("locale").getAsString()).isEqualTo("en");
    }

    @Test
    void updateCollateralPassesAllChangedFieldsToTheDomain() throws Exception {
        var request = mapper.readValue("""
                {"collateralTypeId":24,"value":2000.25,"description":"Red house","locale":"en"}
                """, LoansLoandIdCollateralsCollateralIdRequest.class);
        CodeValue type = mock(CodeValue.class);
        when(type.getId()).thenReturn(23L);
        var collateral = LoanCollateral.from(type, new BigDecimal("1500.50"), "Blue car");

        resource.updateCollateral(1L, 2L, request);

        Map<String, Object> changes = collateral.update(JsonCommand.fromJsonElement(2L, commandPayload(), new FromJsonHelper()));
        assertThat(changes).containsEntry("collateralTypeId", 24L).containsEntry("value", new BigDecimal("2000.25"))
                .containsEntry("description", "Red house");
    }

    @Test
    void updatingOnlyDescriptionKeepsTheExistingTypeAndValue() throws Exception {
        var request = mapper.readValue("""
                {"description":"Updated description"}
                """, LoansLoandIdCollateralsCollateralIdRequest.class);
        CodeValue type = mock(CodeValue.class);
        when(type.getId()).thenReturn(24L);
        var collateral = LoanCollateral.from(type, new BigDecimal("2000.25"), "Red house");

        resource.updateCollateral(1L, 2L, request);

        JsonElement payload = commandPayload();
        assertThat(payload.getAsJsonObject().keySet()).containsExactly("description");
        Map<String, Object> changes = collateral.update(JsonCommand.fromJsonElement(2L, payload, new FromJsonHelper()));
        assertThat(changes).containsExactlyEntriesOf(Map.of("description", "Updated description"));
        assertThat(collateral.toData().getValue()).isEqualByComparingTo("2000.25");
    }

    private JsonElement commandPayload() {
        ArgumentCaptor<CommandWrapper> command = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(commands).logCommandSource(command.capture());
        return JsonParser.parseString(command.getValue().getJson());
    }
}
