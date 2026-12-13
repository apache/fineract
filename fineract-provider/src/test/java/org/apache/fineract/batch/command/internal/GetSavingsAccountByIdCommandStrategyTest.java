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
package org.apache.fineract.batch.command.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import jakarta.ws.rs.HttpMethod;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.UriInfo;
import java.util.stream.Stream;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.fineract.batch.domain.BatchRequest;
import org.apache.fineract.batch.domain.BatchResponse;
import org.apache.fineract.infrastructure.core.api.ApiRequestParameterHelper;
import org.apache.fineract.infrastructure.core.api.MutableUriInfo;
import org.apache.fineract.infrastructure.core.serialization.ApiRequestJsonSerializationSettings;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.portfolio.savings.api.SavingsAccountsApiResource;
import org.apache.fineract.portfolio.savings.api.SavingsApiSetConstants;
import org.apache.fineract.portfolio.savings.data.SavingsAccountData;
import org.apache.http.HttpStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

/**
 * The {@link GetSavingsAccountByIdCommandStrategy} test class.
 */
public class GetSavingsAccountByIdCommandStrategyTest {

    /**
     * Query parameter provider.
     *
     * @return the test data stream
     */
    private static Stream<Arguments> provideQueryParameters() {
        return Stream.of(Arguments.of(null, "all", null, 0), Arguments.of("chargeStatus=all", "all", null, 1),
                Arguments.of("chargeStatus=active", "active", null, 1), Arguments.of("associations=charges", "all", "charges", 1),
                Arguments.of("chargeStatus=all&associations=transactions,charges", "all", "transactions,charges", 2),
                Arguments.of("chargeStatus=all&associations=charges&fields=id,accountNo", "all", "charges", 3));
    }

    /**
     * Test {@link GetSavingsAccountByIdCommandStrategy#execute} happy path scenario.
     */
    @ParameterizedTest
    @MethodSource("provideQueryParameters")
    public void testExecuteSuccessScenario(final String queryParameter, final String expectedChargeStatus, final String associations,
            final int numberOfQueryParams) {
        final TestContext testContext = new TestContext();

        final Long savingsAccountId = Long.valueOf(RandomStringUtils.secure().nextNumeric(4));
        final BatchRequest request = getBatchRequest(savingsAccountId, queryParameter);
        final String responseBody = "someResponseBody";

        given(testContext.uriInfo.getQueryParameters()).willReturn(new MultivaluedHashMap<>());
        given(testContext.apiRequestParameterHelper.process(any())).willReturn(testContext.settings);
        given(testContext.toApiJsonSerializer.serialize(testContext.settings, testContext.savingsAccountData,
                SavingsApiSetConstants.SAVINGS_ACCOUNT_RESPONSE_DATA_PARAMETERS)).willReturn(responseBody);
        given(testContext.savingsAccountsApiResource.retrieveOne(eq(savingsAccountId), anyBoolean(), any(), any(), any(UriInfo.class)))
                .willReturn(testContext.savingsAccountData);

        final BatchResponse response = testContext.subjectToTest.execute(request, testContext.uriInfo);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SC_OK);
        assertThat(response.getRequestId()).isEqualTo(request.getRequestId());
        assertThat(response.getHeaders()).isEqualTo(request.getHeaders());
        assertThat(response.getBody()).isEqualTo(responseBody);

        verify(testContext.savingsAccountsApiResource).retrieveOne(eq(savingsAccountId), eq(false), eq(expectedChargeStatus),
                eq(associations), testContext.uriInfoCaptor.capture());
        final MutableUriInfo mutableUriInfo = testContext.uriInfoCaptor.getValue();
        assertThat(mutableUriInfo.getAdditionalQueryParameters()).hasSize(numberOfQueryParams);
        if (associations != null) {
            assertThat(mutableUriInfo.getQueryParameters().get("associations")).containsExactly(associations);
        }

        verify(testContext.apiRequestParameterHelper).process(testContext.queryParametersCaptor.capture());
        assertThat(testContext.queryParametersCaptor.getValue()).hasSize(numberOfQueryParams);
    }

    /**
     * Test {@link GetSavingsAccountByIdCommandStrategy#execute} takes a query parameter from the relative URL over the
     * same parameter of the batch request, and keeps the batch request's other parameters.
     */
    @Test
    public void testRelativeUrlQueryParametersOverrideBatchRequestQueryParameters() {
        final TestContext testContext = new TestContext();

        final Long savingsAccountId = Long.valueOf(RandomStringUtils.secure().nextNumeric(4));
        final BatchRequest request = getBatchRequest(savingsAccountId, "chargeStatus=all&fields=id,accountNo");
        final MultivaluedMap<String, String> batchQueryParameters = new MultivaluedHashMap<>();
        batchQueryParameters.add("fields", "id");
        batchQueryParameters.add("template", "true");

        given(testContext.uriInfo.getQueryParameters()).willReturn(batchQueryParameters);
        given(testContext.apiRequestParameterHelper.process(any())).willReturn(testContext.settings);
        given(testContext.savingsAccountsApiResource.retrieveOne(eq(savingsAccountId), anyBoolean(), any(), any(), any(UriInfo.class)))
                .willReturn(testContext.savingsAccountData);

        testContext.subjectToTest.execute(request, testContext.uriInfo);

        verify(testContext.apiRequestParameterHelper).process(testContext.queryParametersCaptor.capture());
        final MultivaluedMap<String, String> queryParameters = testContext.queryParametersCaptor.getValue();
        assertThat(queryParameters.get("fields")).containsExactly("id,accountNo");
        assertThat(queryParameters.get("template")).containsExactly("true");
        assertThat(queryParameters.get("chargeStatus")).containsExactly("all");
    }

    /**
     * Creates and returns a request with the given savings account id.
     *
     * @param savingsAccountId
     *            the savings account id
     * @param queryParameter
     *            the query parameter
     * @return BatchRequest
     */
    private BatchRequest getBatchRequest(final Long savingsAccountId, final String queryParameter) {
        final BatchRequest br = new BatchRequest();
        String relativeUrl = "savingsaccounts/" + savingsAccountId;

        if (queryParameter != null) {
            relativeUrl = relativeUrl + "?" + queryParameter;
        }

        br.setRequestId(Long.valueOf(RandomStringUtils.secure().nextNumeric(5)));
        br.setRelativeUrl(relativeUrl);
        br.setMethod(HttpMethod.GET);
        br.setReference(Long.valueOf(RandomStringUtils.secure().nextNumeric(5)));
        br.setBody("{}");

        return br;
    }

    /**
     * Private test context class used since testng runs in parallel to avoid state between tests
     */
    private static class TestContext {

        /**
         * The subject to test
         */
        private final GetSavingsAccountByIdCommandStrategy subjectToTest;

        /**
         * The mock uri info
         */
        @Mock
        private UriInfo uriInfo;

        /**
         * The mock {@link SavingsAccountsApiResource} object.
         */
        @Mock
        private SavingsAccountsApiResource savingsAccountsApiResource;

        /**
         * The mock serializer turning the typed savings account data into the batch response body.
         */
        @Mock
        private DefaultToApiJsonSerializer<SavingsAccountData> toApiJsonSerializer;

        /**
         * The mock helper reading the serialization settings from the query parameters.
         */
        @Mock
        private ApiRequestParameterHelper apiRequestParameterHelper;

        /**
         * The mock serialization settings.
         */
        @Mock
        private ApiRequestJsonSerializationSettings settings;

        /**
         * The mock savings account data returned by the resource.
         */
        @Mock
        private SavingsAccountData savingsAccountData;

        /**
         * The uri info captor
         */
        @Captor
        private ArgumentCaptor<MutableUriInfo> uriInfoCaptor;

        /**
         * The captor of the query parameters the serialization settings are read from
         */
        @Captor
        private ArgumentCaptor<MultivaluedMap<String, String>> queryParametersCaptor;

        /**
         * Test Context constructor
         */
        TestContext() {
            MockitoAnnotations.openMocks(this);
            subjectToTest = new GetSavingsAccountByIdCommandStrategy(savingsAccountsApiResource, toApiJsonSerializer,
                    apiRequestParameterHelper);
        }
    }
}
