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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.core.annotation.PartialResponseParameters;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.apache.fineract.infrastructure.core.exceptionmapper.UnsupportedParameterExceptionMapper;
import org.apache.fineract.infrastructure.core.jersey.serializer.legacy.JacksonLocalDateArrayModule;
import org.apache.fineract.infrastructure.core.jersey.serializer.legacy.JsonLocalDateArrayFormat;
import org.apache.fineract.infrastructure.core.service.Page;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PartialResponseFilterTest {

    private static final String[] SUPPORTED = { "id", "accountType", "prefixType" };

    private final ObjectMapper objectMapper = new ObjectMapper();
    private PartialResponseFilter underTest;
    private ContainerRequestContext requestContext;
    private ContainerResponseContext responseContext;
    private MultivaluedMap<String, String> queryParameters;

    @PartialResponseParameters({ "id", "accountType", "prefixType" })
    private static final class AnnotatedResource {}

    private record Nested(Long id, String code, String value) {
    }

    private record Item(Long id, Nested accountType, Nested prefixType, String prefixCharacter) {
    }

    private record WithOptions(Long id, Map<String, Nested> options) {
    }

    private record Loan(Long id, BigDecimal originalLoan) {
    }

    private record WithAmounts(Long id, Nested accountType, BigDecimal amountPaid, BigDecimal principal, Integer count, Long total,
            Double rate, Loan loan, List<Loan> loans) {
    }

    @PartialResponseParameters({ "id", "options" })
    private static final class MapResource {}

    // Only looked up through getDeclaredMethod for its annotation, which Error Prone does not see as a use
    @SuppressWarnings("unused")
    @PartialResponseParameters({ "version", "status" })
    private static void methodWithItsOwnParameters() {
        // only the annotation is used, the method is never called
    }

    private record Dated(Long id, LocalDate activationDate, String name) {
    }

    // Only looked up through getDeclaredMethod for its annotations, which Error Prone does not see as a use
    @SuppressWarnings("unused")
    @JsonLocalDateArrayFormat
    @PartialResponseParameters({ "id", "activationDate", "name" })
    private static void methodWithLocalDateArrayFormat() {
        // only the annotations are used, the method is never called
    }

    @BeforeEach
    void setUp() {
        underTest = new PartialResponseFilter(objectMapper, new UnsupportedParameterExceptionMapper());
        requestContext = mock(ContainerRequestContext.class);
        responseContext = mock(ContainerResponseContext.class);
        queryParameters = new MultivaluedHashMap<>();
        final UriInfo uriInfo = mock(UriInfo.class);
        lenient().when(uriInfo.getQueryParameters()).thenReturn(queryParameters);
        lenient().when(requestContext.getUriInfo()).thenReturn(uriInfo);
        lenient().when(requestContext.getMethod()).thenReturn(HttpMethod.GET);
        lenient().when(responseContext.getStatusInfo()).thenReturn(Response.Status.OK);
        lenient().when(responseContext.getMediaType()).thenReturn(MediaType.APPLICATION_JSON_TYPE);
        lenient().when(responseContext.getEntityAnnotations()).thenReturn(new Annotation[0]);
    }

    private void withSupportedParameters(final String... parameters) {
        final ResourceInfo resourceInfo = mock(ResourceInfo.class);
        if (parameters.length == 0) {
            lenient().when(resourceInfo.getResourceClass()).thenAnswer(invocation -> EmptyAnnotatedResource.class);
        } else {
            lenient().when(resourceInfo.getResourceClass()).thenAnswer(invocation -> AnnotatedResource.class);
        }
        underTest.setResourceInfo(resourceInfo);
    }

    @PartialResponseParameters({})
    private static final class EmptyAnnotatedResource {}

    private JsonNode capturePrunedEntity() {
        final ArgumentCaptor<Object> entity = ArgumentCaptor.forClass(Object.class);
        verify(responseContext).setEntity(entity.capture(), any(), any());
        return (JsonNode) entity.getValue();
    }

    @Test
    void withoutFieldsParameterTheResponseIsLeftAlone() {
        withSupportedParameters(SUPPORTED);
        when(responseContext.getEntity()).thenReturn(new Item(1L, null, null, "LN"));

        underTest.filter(requestContext, responseContext);

        verify(responseContext, never()).setEntity(any(), any(), any());
    }

    @Test
    void aSupportedSubsetDropsTheOtherSupportedParametersAtEveryDepth() {
        withSupportedParameters(SUPPORTED);
        queryParameters.putSingle("fields", "accountType,prefixType");
        when(responseContext.getEntity())
                .thenReturn(List.of(new Item(1L, new Nested(2L, "accountType.loan", "LOAN"), new Nested(401L, "prefix", "PREFIX"), "LN")));

        underTest.filter(requestContext, responseContext);

        final JsonNode pruned = capturePrunedEntity();
        final JsonNode item = pruned.get(0);
        assertFalse(item.has("id"), "id is supported but was not requested");
        assertFalse(item.get("accountType").has("id"), "nested id is dropped by name at any depth");
        assertTrue(item.has("accountType"));
        assertTrue(item.has("prefixType"));
        assertEquals("LN", item.get("prefixCharacter").asText(), "a field outside the supported set is never dropped");
    }

    @Test
    void anUnsupportedFieldIsRejected() {
        withSupportedParameters(SUPPORTED);
        queryParameters.putSingle("fields", "bogus");
        when(responseContext.getEntity()).thenReturn(new Item(1L, null, null, "LN"));

        underTest.filter(requestContext, responseContext);

        verify(responseContext).setStatus(Response.Status.BAD_REQUEST.getStatusCode());
        final ArgumentCaptor<Object> entity = ArgumentCaptor.forClass(Object.class);
        verify(responseContext).setEntity(entity.capture(), any(), any());
        assertTrue(entity.getValue() instanceof ApiGlobalErrorResponse);
    }

    @Test
    void withoutASupportedSetOnlyTheRequestedNamesAreKept() {
        withSupportedParameters();
        queryParameters.putSingle("fields", "id");
        when(responseContext.getEntity()).thenReturn(new Item(1L, new Nested(2L, "code", "value"), null, "LN"));

        underTest.filter(requestContext, responseContext);

        final JsonNode pruned = capturePrunedEntity();
        assertTrue(pruned.has("id"));
        assertFalse(pruned.has("prefixCharacter"), "anything not requested is dropped");
        assertFalse(pruned.has("accountType"));
    }

    @Test
    void aPagedResponseIsPrunedInsideItsPageItems() {
        withSupportedParameters(SUPPORTED);
        queryParameters.putSingle("fields", "accountType");
        final Page<Item> page = new Page<>(List.of(new Item(1L, new Nested(2L, "code", "value"), null, "LN")), 1);
        when(responseContext.getEntity()).thenReturn(page);

        underTest.filter(requestContext, responseContext);

        final JsonNode pruned = capturePrunedEntity();
        assertEquals(1, pruned.get("totalFilteredRecords").asInt(), "the page wrapper itself is untouched");
        final JsonNode item = pruned.get("pageItems").get(0);
        assertFalse(item.has("id"));
        assertTrue(item.has("accountType"));
        assertNull(item.get("prefixType"), "null properties are not written in the first place");
    }

    @Test
    void aWriteIsLeftAloneEvenWhenItsResourceIsAnnotated() {
        withSupportedParameters(SUPPORTED);
        when(requestContext.getMethod()).thenReturn(HttpMethod.POST);
        queryParameters.putSingle("fields", "bogus");

        underTest.filter(requestContext, responseContext);

        verify(responseContext, never()).setStatus(anyInt());
        verify(responseContext, never()).setEntity(any(), any(), any());
    }

    @Test
    void anErrorResponseIsLeftAlone() {
        withSupportedParameters(SUPPORTED);
        when(responseContext.getStatusInfo()).thenReturn(Response.Status.NOT_FOUND);
        queryParameters.putSingle("fields", "id");

        underTest.filter(requestContext, responseContext);

        verify(responseContext, never()).setEntity(any(), any(), any());
    }

    @Test
    void anErrorResponseOnAnIncludeOnlyResourceIsNotPruned() {
        withSupportedParameters();
        when(responseContext.getStatusInfo()).thenReturn(Response.Status.NOT_FOUND);
        queryParameters.putSingle("fields", "id");

        underTest.filter(requestContext, responseContext);

        verify(responseContext, never()).setEntity(any(), any(), any());
    }

    @Test
    void theKeysOfASerializedMapAreNotPruned() {
        final ResourceInfo resourceInfo = mock(ResourceInfo.class);
        when(resourceInfo.getResourceClass()).thenAnswer(invocation -> MapResource.class);
        underTest.setResourceInfo(resourceInfo);
        queryParameters.putSingle("fields", "options");
        when(responseContext.getEntity()).thenReturn(new WithOptions(1L, Map.of("id", new Nested(2L, "code", "value"))));
        when(responseContext.getEntityType()).thenReturn(WithOptions.class);

        underTest.filter(requestContext, responseContext);

        final JsonNode pruned = capturePrunedEntity();
        assertFalse(pruned.has("id"), "the property is pruned");
        assertTrue(pruned.get("options").has("id"), "a map key that happens to match is data, not a property");
        assertFalse(pruned.get("options").get("id").has("id"), "the value is still a bean and is pruned");
    }

    @Test
    void aMethodLevelAnnotationOverridesTheClassOne() throws Exception {
        withSupportedParameters(SUPPORTED);
        when(responseContext.getEntityAnnotations())
                .thenReturn(PartialResponseFilterTest.class.getDeclaredMethod("methodWithItsOwnParameters").getAnnotations());
        queryParameters.putSingle("fields", "status");
        when(responseContext.getEntity()).thenReturn(Map.of("version", 2, "status", "success", "id", 7));

        underTest.filter(requestContext, responseContext);

        final JsonNode pruned = capturePrunedEntity();
        assertFalse(pruned.has("version"), "version is supported by the method annotation but was not requested");
        assertTrue(pruned.has("status"));
        assertTrue(pruned.has("id"), "id is not in the method's set, so it is never a candidate");
    }

    @Test
    void aResourceWithNoAnnotationDoesNotTakePartInPartialResponses() {
        final ResourceInfo resourceInfo = mock(ResourceInfo.class);
        when(resourceInfo.getResourceClass()).thenAnswer(invocation -> Map.class);
        underTest.setResourceInfo(resourceInfo);
        queryParameters.putSingle("fields", "id");
        when(responseContext.getEntity()).thenReturn(new Item(1L, null, null, "LN"));

        underTest.filter(requestContext, responseContext);

        verify(responseContext, never()).setEntity(any(), any(), any());
    }

    @Test
    void theAnnotationsOfTheResourceMethodAreFoundWhenJerseyPassesNone() throws Exception {
        final ResourceInfo resourceInfo = mock(ResourceInfo.class);
        when(resourceInfo.getResourceMethod()).thenReturn(PartialResponseFilterTest.class.getDeclaredMethod("methodWithItsOwnParameters"));
        underTest.setResourceInfo(resourceInfo);
        queryParameters.putSingle("fields", "status");
        when(responseContext.getEntity()).thenReturn(Map.of("version", 2, "status", "success"));

        underTest.filter(requestContext, responseContext);

        final JsonNode pruned = capturePrunedEntity();
        assertFalse(pruned.has("version"));
        assertTrue(pruned.has("status"));
    }

    @Test
    void parametersDeclaredForTheRequestOverrideTheAnnotations() {
        withSupportedParameters(SUPPORTED);
        final Map<String, Object> properties = new HashMap<>();
        doAnswer(invocation -> properties.put(invocation.getArgument(0), invocation.getArgument(1))).when(requestContext)
                .setProperty(anyString(), any());
        when(requestContext.getProperty(anyString())).thenAnswer(invocation -> properties.get(invocation.<String>getArgument(0)));
        PartialResponseFilter.setSupportedParameters(requestContext, Set.of("prefixType", "prefixCharacter"));
        queryParameters.putSingle("fields", "prefixType");
        when(responseContext.getEntity()).thenReturn(new Item(1L, null, new Nested(401L, "prefix", "PREFIX"), "LN"));

        underTest.filter(requestContext, responseContext);

        final JsonNode pruned = capturePrunedEntity();
        assertTrue(pruned.has("id"), "id is only in the annotation's set, which the declared set replaces");
        assertFalse(pruned.has("prefixCharacter"), "prefixCharacter is in the declared set but was not requested");
        assertTrue(pruned.has("prefixType"));
    }

    private static WithAmounts withAmounts() {
        return new WithAmounts(1L, new Nested(2L, "code", "value"), new BigDecimal("500.000000"), new BigDecimal("1000"), 7,
                9007199254740993L, 0.1, new Loan(3L, new BigDecimal("5300.000000")), List.of(new Loan(4L, new BigDecimal("10000.000000"))));
    }

    @Test
    void aPrunedResponseKeepsTheScaleOfItsBigDecimalsAtEveryDepth() throws Exception {
        withSupportedParameters(SUPPORTED);
        queryParameters.putSingle("fields", "accountType");
        when(responseContext.getEntity()).thenReturn(withAmounts());

        underTest.filter(requestContext, responseContext);

        assertEquals("{\"accountType\":{\"code\":\"code\",\"value\":\"value\"},\"amountPaid\":500.000000,\"principal\":1000,\"count\":7,"
                + "\"total\":9007199254740993,\"rate\":0.1,\"loan\":{\"originalLoan\":5300.000000},"
                + "\"loans\":[{\"originalLoan\":10000.000000}]}", objectMapper.writeValueAsString(capturePrunedEntity()));
    }

    @Test
    void aResponseWithNothingToPruneIsWrittenAsTheUnfilteredOne() throws Exception {
        withSupportedParameters(SUPPORTED);
        queryParameters.putSingle("fields", String.join(",", SUPPORTED));
        when(responseContext.getEntity()).thenReturn(withAmounts());

        underTest.filter(requestContext, responseContext);

        assertEquals(objectMapper.writeValueAsString(withAmounts()), objectMapper.writeValueAsString(capturePrunedEntity()));
    }

    @Test
    void thePrunedResponseKeepsTheLocalDateArrayFormatOfItsResourceMethod() throws Exception {
        final PartialResponseFilter filter = new PartialResponseFilter(new ObjectMapper().registerModule(new JacksonLocalDateArrayModule()),
                new UnsupportedParameterExceptionMapper());
        final ResourceInfo resourceInfo = mock(ResourceInfo.class);
        when(resourceInfo.getResourceMethod())
                .thenReturn(PartialResponseFilterTest.class.getDeclaredMethod("methodWithLocalDateArrayFormat"));
        filter.setResourceInfo(resourceInfo);
        queryParameters.putSingle("fields", "activationDate");
        when(responseContext.getEntity()).thenReturn(new Dated(1L, LocalDate.of(2026, 3, 4), "group"));

        filter.filter(requestContext, responseContext);

        final JsonNode pruned = capturePrunedEntity();
        assertEquals("{\"activationDate\":[2026,3,4]}", pruned.toString());
    }

    @Test
    void nullSupportedParametersFallsBackToIncludeOnlyFiltering() {
        final Map<String, Object> properties = new HashMap<>();
        doAnswer(invocation -> properties.put(invocation.getArgument(0), invocation.getArgument(1))).when(requestContext)
                .setProperty(anyString(), any());
        when(requestContext.getProperty(anyString())).thenAnswer(invocation -> properties.get(invocation.<String>getArgument(0)));
        PartialResponseFilter.setSupportedParameters(requestContext, null);
        queryParameters.putSingle("fields", "prefixType");
        when(responseContext.getEntity()).thenReturn(new Item(1L, null, new Nested(401L, "prefix", "PREFIX"), "LN"));

        underTest.filter(requestContext, responseContext);

        final JsonNode pruned = capturePrunedEntity();
        assertFalse(pruned.has("id"));
        assertFalse(pruned.has("prefixCharacter"));
        assertTrue(pruned.has("prefixType"));
    }
}
