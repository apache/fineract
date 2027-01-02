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
package org.apache.fineract.test.stepdef.common;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import feign.Headers;
import feign.Param;
import feign.RequestLine;
import feign.Response;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.ObjectMapperFactory;
import org.apache.fineract.client.models.PostClientsClientIdResponse;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostOfficesResponse;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class ClientTransferProposalDateStepDef extends AbstractStepDef {

    private final FineractFeignClient fineractClient;

    // The transfer command needs fields omitted by the generated request. The date endpoints return a JSON array or
    // HTTP 204.
    @Headers({ "Accept: application/json", "Content-Type: application/json" })
    public interface ClientTransferApi {

        @RequestLine("POST /v1/clients/{clientId}?command={command}")
        PostClientsClientIdResponse command(@Param("clientId") Long clientId, @Param("command") String command,
                Map<String, Object> request);

        @RequestLine("GET /v1/clients/{clientId}/transferproposaldate")
        Response proposalDate(@Param("clientId") Long clientId);

        @RequestLine("GET /v1/clients/external-id/{externalId}/transferproposaldate")
        Response proposalDateByExternalId(@Param("externalId") String externalId);
    }

    @When("Admin proposes a transfer of the last created client to the last created office on {string}")
    public void proposeTransfer(final String date) {
        final PostOfficesResponse office = testContext().get(TestContextKey.OFFICE_CREATE_RESPONSE);
        assertThat(office).isNotNull();
        final Long clientId = createdClient().getClientId();
        ok(() -> transferApi().command(clientId, "proposeTransfer",
                Map.of("destinationOfficeId", office.getOfficeId(), "transferDate", date, "dateFormat", "yyyy-MM-dd", "locale", "en")));
    }

    @When("Admin withdraws the last created client's transfer proposal")
    public void withdrawTransfer() {
        final Long clientId = createdClient().getClientId();
        ok(() -> transferApi().command(clientId, "withdrawTransfer", Map.of()));
    }

    @Then("The last created client has no transfer proposal date")
    public void hasNoTransferProposalDate() throws IOException {
        assertProposalDate(null);
    }

    @Then("The last created client has transfer proposal date {string}")
    public void hasTransferProposalDate(final String date) throws IOException {
        assertProposalDate(LocalDate.parse(date));
    }

    private void assertProposalDate(final LocalDate expected) throws IOException {
        final PostClientsResponse client = createdClient();
        assertThat(client.getResourceExternalId()).isNotBlank();
        final ClientTransferApi api = transferApi();
        try (Response response = api.proposalDate(client.getClientId())) {
            assertResponse(response, expected);
        }
        try (Response response = api.proposalDateByExternalId(client.getResourceExternalId())) {
            assertResponse(response, expected);
        }
    }

    private void assertResponse(final Response response, final LocalDate expected) throws IOException {
        final String url = response.request().url();
        assertThat(response.status()).as("HTTP status for GET %s", url).isEqualTo(expected == null ? 204 : 200);
        if (expected != null) {
            assertThat(response.body()).as("Response body for GET %s", url).isNotNull();
            final int[] date = ObjectMapperFactory.getShared().readValue(response.body().asInputStream(), int[].class);
            assertThat(date).as("Transfer proposal date for GET %s", url).containsExactly(expected.getYear(), expected.getMonthValue(),
                    expected.getDayOfMonth());
        }
    }

    private PostClientsResponse createdClient() {
        final PostClientsResponse client = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
        assertThat(client).isNotNull();
        assertThat(client.getClientId()).isNotNull();
        return client;
    }

    private ClientTransferApi transferApi() {
        return fineractClient.create(ClientTransferApi.class);
    }
}
