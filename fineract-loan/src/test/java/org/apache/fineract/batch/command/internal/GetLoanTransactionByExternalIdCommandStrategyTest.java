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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import jakarta.ws.rs.HttpMethod;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.UriInfo;
import java.util.UUID;
import java.util.stream.Stream;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.fineract.batch.domain.BatchRequest;
import org.apache.fineract.batch.domain.BatchResponse;
import org.apache.fineract.infrastructure.core.api.ApiRequestParameterHelper;
import org.apache.fineract.infrastructure.core.serialization.ApiRequestJsonSerializationSettings;
import org.apache.fineract.infrastructure.core.serialization.DefaultToApiJsonSerializer;
import org.apache.fineract.portfolio.loanaccount.api.LoanTransactionApiConstants;
import org.apache.fineract.portfolio.loanaccount.api.LoanTransactionsApi;
import org.apache.fineract.portfolio.loanaccount.data.LoanTransactionData;
import org.apache.http.HttpStatus;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

/**
 * Test class for {@link GetLoanTransactionByExternalIdCommandStrategy}.
 */
public class GetLoanTransactionByExternalIdCommandStrategyTest {

    private static Stream<Arguments> provideQueryParameters() {
        return Stream.of(Arguments.of(null, 0), Arguments.of("id,date,amount", 1));
    }

    /**
     * Test {@link GetLoanTransactionByExternalIdCommandStrategy#execute} happy path scenario.
     */
    @ParameterizedTest
    @MethodSource("provideQueryParameters")
    public void testExecuteSuccessScenario(final String fields, final int noOfQueryParams) {
        // given
        final TestContext testContext = new TestContext();

        final String loanExternalId = UUID.randomUUID().toString();
        final String transactionExternalId = UUID.randomUUID().toString();
        final BatchRequest request = getBatchRequest(loanExternalId, transactionExternalId, fields);
        final String responseBody = "{\"id\":12,\"officeId\":1,\"officeName\":\"Head Office\",\"type\":{\"id\":10,\"code\":"
                + "\"loanTransactionType.accrual\",\"value\":\"Accrual\",\"disbursement\":false,\"repaymentAtDisbursement\":false,"
                + "\"repayment\":false,\"contra\":false,\"waiveInterest\":false,\"waiveCharges\":false,\"accrual\":true,\"writeOff\":false,"
                + "\"recoveryRepayment\":false,\"initiateTransfer\":false,\"approveTransfer\":false,\"withdrawTransfer\":false,"
                + "\"rejectTransfer\":false,\"chargePayment\":false,\"refund\":false,\"refundForActiveLoans\":false},\"date\":[2022,3,29],"
                + "\"currency\":{\"code\":\"EUR\",\"name\":\"Euro\",\"decimalPlaces\":2,\"inMultiplesOf\":0,\"displaySymbol\":\"€\","
                + "\"nameCode\":\"currency.EUR\",\"displayLabel\":\"Euro (€)\"},\"amount\":0.000000,\"netDisbursalAmount\":200.000000,"
                + "\"principalPortion\":0,\"interestPortion\":0.000000,\"feeChargesPortion\":0,\"penaltyChargesPortion\":0,\"overpaymentPortion\":0,"
                + "\"unrecognizedIncomePortion\":0,\"outstandingLoanBalance\":0,\"submittedOnDate\":[2022,3,29],\"manuallyReversed\":false,"
                + "\"loanChargePaidByList\":[],\"numberOfRepayments\":0}";

        final LoanTransactionData transactionData = LoanTransactionData.builder().id(12L).build();
        final MultivaluedHashMap<String, String> batchQueryParameters = new MultivaluedHashMap<>();
        given(testContext.uriInfo.getQueryParameters()).willReturn(batchQueryParameters);
        given(testContext.apiRequestParameterHelper.process(batchQueryParameters)).willReturn(testContext.settings);
        given(testContext.loanTransactionsApiResource.retrieveTransactionByLoanExternalIdAndTransactionExternalId(eq(loanExternalId),
                eq(transactionExternalId), eq(fields), any(UriInfo.class))).willReturn(transactionData);
        given(testContext.toApiJsonSerializer.serialize(testContext.settings, transactionData,
                LoanTransactionApiConstants.LOAN_TRANSACTION_RESPONSE_DATA_PARAMETERS)).willReturn(responseBody);

        // when
        final BatchResponse response = testContext.subjectToTest.execute(request, testContext.uriInfo);

        // then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SC_OK);
        assertThat(response.getRequestId()).isEqualTo(request.getRequestId());
        assertThat(response.getHeaders()).isEqualTo(request.getHeaders());
        assertThat(response.getBody()).isEqualTo(responseBody);
        // as before, the settings and the UriInfo are the batch request's, not the relative URL's
        verify(testContext.apiRequestParameterHelper).process(same(batchQueryParameters));
        verify(testContext.loanTransactionsApiResource).retrieveTransactionByLoanExternalIdAndTransactionExternalId(eq(loanExternalId),
                eq(transactionExternalId), eq(fields), same(testContext.uriInfo));
    }

    /**
     * Creates and returns a request with the given loan external id and transaction external id.
     *
     * @param loanExternalId
     *            the loan external id
     * @param transactionExternalId
     *            the transaction external id
     * @return BatchRequest
     */
    private BatchRequest getBatchRequest(final String loanExternalId, final String transactionExternalId, final String fields) {

        final BatchRequest br = new BatchRequest();
        String relativeUrl = "loans/external-id/" + loanExternalId + "/transactions/external-id/" + transactionExternalId;
        if (fields != null) {
            relativeUrl = relativeUrl + "?fields=" + fields;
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
         * The Mock UriInfo
         */
        @Mock
        private UriInfo uriInfo;

        /**
         * The Mock {@link LoanTransactionsApi}
         */
        @Mock
        private LoanTransactionsApi loanTransactionsApiResource;

        @Mock
        private DefaultToApiJsonSerializer<LoanTransactionData> toApiJsonSerializer;

        @Mock
        private ApiRequestParameterHelper apiRequestParameterHelper;

        @Mock
        private ApiRequestJsonSerializationSettings settings;

        /**
         * The class under test.
         */
        private final GetLoanTransactionByExternalIdCommandStrategy subjectToTest;

        /**
         * Constructor.
         */

        TestContext() {
            MockitoAnnotations.openMocks(this);
            subjectToTest = new GetLoanTransactionByExternalIdCommandStrategy(loanTransactionsApiResource, toApiJsonSerializer,
                    apiRequestParameterHelper);
        }
    }
}
