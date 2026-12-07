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
package org.apache.fineract.infrastructure.core.jersey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.HttpMethod;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.apache.fineract.infrastructure.core.api.ApiRequestParameterHelper;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exceptionmapper.UnsupportedParameterExceptionMapper;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.infrastructure.core.serialization.ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.portfolio.charge.data.ChargeData;
import org.apache.fineract.portfolio.loanaccount.api.LoanChargesApiConstants;
import org.apache.fineract.portfolio.loanaccount.api.LoanChargesApiResource;
import org.apache.fineract.portfolio.loanaccount.api.LoanDisbursementDetailApiResource;
import org.apache.fineract.portfolio.loanaccount.data.DisbursementData;
import org.apache.fineract.portfolio.loanaccount.data.LoanChargeData;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * The loan charge and disbursement detail reads used to apply {@code ?fields=} with the Gson serializer and their
 * supported set. They now return the object and {@link PartialResponseFilter} prunes it with the set declared on the
 * resource method. Each test runs both on the same object and names and compares the JSON.
 */
class LoanChargeAndDisbursementPartialResponseTest {

    private static final CurrencyData USD = CurrencyData.builder().code("USD").name("US Dollar").decimalPlaces(2).inMultiplesOf(0)
            .displaySymbol("$").nameCode("currency.USD").displayLabel("US Dollar ($)").build();
    private static final Set<String> DISBURSEMENT_PARAMETERS = Set.of("id", "expectedDisbursementDate", "actualDisbursementDate",
            "principal", "approvedPrincipal");

    private final ObjectMapper objectMapper = JacksonWireFormatCharacterizationTest.webObjectMapper();
    private final ApiRequestParameterHelper apiRequestParameterHelper = new ApiRequestParameterHelper();
    private final DefaultToApiJsonSerializer<Object> gson = new DefaultToApiJsonSerializer<>(
            new ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson(), null, new GoogleGsonSerializerHelper());

    @Test
    void loanChargeTemplateWithNestedChargeOptions() throws Exception {
        final LoanChargeData template = LoanChargeData.template(
                List.of(ChargeData.builder().id(2L).name("Processing fee").currency(USD).amount(new BigDecimal("12.500000")).build(),
                        ChargeData.builder().id(3L).name("Late fee").currency(USD).amount(new BigDecimal("5.000000")).build()));
        final Method method = LoanChargesApiResource.class.getMethod("retrieveTemplate", Long.class, UriInfo.class);

        assertSameAsGson(method, template, "chargeOptions");
        assertSameAsGson(method, template, "chargeOptions,name,amount");
        assertSameAsGson(method, template, "name,currency");
    }

    @Test
    void loanChargeAndLoanCharges() throws Exception {
        final LoanChargeData charge = LoanChargeData.builder().id(4L).chargeId(2L).loanId(1L).name("Processing fee").currency(USD)
                .dueDate(LocalDate.of(2026, 3, 15)).amount(new BigDecimal("12.500000")).amountOutstanding(new BigDecimal("12.500000"))
                .amountOrPercentage(new BigDecimal("12.500000")).externalId(new ExternalId("charge-ext-1"))
                .externalLoanId(new ExternalId("loan-ext-1")).build();

        assertSameAsGson(LoanChargesApiResource.class.getMethod("retrieveLoanCharge", Long.class, Long.class, UriInfo.class), charge,
                "name,amountOrPercentage");
        assertSameAsGson(LoanChargesApiResource.class.getMethod("retrieveLoanCharge", Long.class, Long.class, UriInfo.class), charge,
                "id,externalId,currency");
        assertSameAsGson(LoanChargesApiResource.class.getMethod("retrieveAllLoanCharges", Long.class, UriInfo.class),
                List.of(charge, charge), "id,amountOutstanding");
    }

    @Test
    void disbursementDetailWithDates() throws Exception {
        final DisbursementData disbursement = new DisbursementData(1L, 2L, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 3),
                new BigDecimal("6000.000000"), null, null, null, null);
        final Method method = LoanDisbursementDetailApiResource.class.getMethod("retriveDetail", Long.class, Long.class, UriInfo.class);

        assertSameAsGson(method, disbursement, "expectedDisbursementDate,principal");
        assertSameAsGson(method, disbursement, "id,actualDisbursementDate");
    }

    private void assertSameAsGson(final Method resourceMethod, final Object entity, final String fields) throws Exception {
        final MultivaluedMap<String, String> queryParameters = new MultivaluedHashMap<>();
        queryParameters.putSingle("fields", fields);

        final String fromFilter = objectMapper.writeValueAsString(filter(resourceMethod, entity, queryParameters));
        final String fromGson = gson(resourceMethod, entity, queryParameters);

        assertEquals(fromGson, fromFilter, () -> resourceMethod.getName() + "?fields=" + fields);
    }

    /** What the resources wrote before they returned the object: the Gson serializer with their supported set. */
    @SuppressWarnings("unchecked")
    private String gson(final Method resourceMethod, final Object entity, final MultivaluedMap<String, String> queryParameters) {
        final Set<String> supported = resourceMethod.getDeclaringClass() == LoanDisbursementDetailApiResource.class
                ? DISBURSEMENT_PARAMETERS
                : LoanChargesApiConstants.LOAN_CHARGE_RESPONSE_DATA_PARAMETERS;
        return entity instanceof Collection<?> collection
                ? gson.serialize(apiRequestParameterHelper.process(queryParameters), (Collection<Object>) collection, supported)
                : gson.serialize(apiRequestParameterHelper.process(queryParameters), entity, supported);
    }

    private JsonNode filter(final Method resourceMethod, final Object entity, final MultivaluedMap<String, String> queryParameters) {
        final PartialResponseFilter filter = new PartialResponseFilter(objectMapper, new UnsupportedParameterExceptionMapper());
        final ResourceInfo resourceInfo = mock(ResourceInfo.class);
        lenient().when(resourceInfo.getResourceMethod()).thenReturn(resourceMethod);
        lenient().when(resourceInfo.getResourceClass()).thenAnswer(invocation -> resourceMethod.getDeclaringClass());
        filter.setResourceInfo(resourceInfo);

        final UriInfo uriInfo = mock(UriInfo.class);
        when(uriInfo.getQueryParameters()).thenReturn(queryParameters);
        final ContainerRequestContext requestContext = mock(ContainerRequestContext.class);
        when(requestContext.getUriInfo()).thenReturn(uriInfo);
        when(requestContext.getMethod()).thenReturn(HttpMethod.GET);
        final ContainerResponseContext responseContext = mock(ContainerResponseContext.class);
        when(responseContext.getStatusInfo()).thenReturn(Response.Status.OK);
        when(responseContext.getMediaType()).thenReturn(MediaType.APPLICATION_JSON_TYPE);
        // Jersey passes no annotations when the resource is a Spring proxy, so the filter has to find the method's own
        when(responseContext.getEntityAnnotations()).thenReturn(new Annotation[0]);
        when(responseContext.getEntity()).thenReturn(entity);
        when(responseContext.getEntityType()).thenReturn(resourceMethod.getGenericReturnType());

        filter.filter(requestContext, responseContext);

        final ArgumentCaptor<Object> pruned = ArgumentCaptor.forClass(Object.class);
        verify(responseContext).setEntity(pruned.capture(), any(), any());
        return (JsonNode) pruned.getValue();
    }
}
