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

import feign.HeaderMap;
import feign.RequestLine;
import feign.Response;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.AuditsApi.RetrieveAuditEntriesQueryParams;
import org.apache.fineract.client.models.PostUsersResponse;
import org.apache.fineract.test.api.ApiProperties;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

/**
 * How the API treats the credentials and the tenant of a request.
 */
@RequiredArgsConstructor
public class RequestSecurityStepDef extends AbstractStepDef {

    private static final String LAST_RESPONSE_STATUS = "requestSecurityLastStatus";
    private static final String LAST_RESPONSE_HEADERS = "requestSecurityLastHeaders";

    private final FineractFeignClient fineractClient;
    private final ApiProperties apiProperties;

    @When("A request for an office is sent with a bearer token that names tenant {string} and is not signed")
    public void requestWithUnsignedBearerToken(final String tenant) {
        send(apiProperties.getTenantId(), Map.of("Authorization", "Bearer " + unsignedToken(tenant)));
    }

    @When("A request for an office is sent with the admin credentials for tenant {string}")
    public void requestWithAdminCredentialsForTenant(final String tenant) {
        send(tenant, Map.of("Authorization", basic(apiProperties.getUsername(), apiProperties.getPassword())));
    }

    @When("A request for an office is sent with the admin credentials")
    public void requestWithAdminCredentials() {
        requestWithAdminCredentialsForTenant(apiProperties.getTenantId());
    }

    @When("A request for an office is sent with only a session cookie")
    public void requestWithOnlySessionCookie() {
        send(apiProperties.getTenantId(), Map.of("Cookie", "JSESSIONID=0123456789ABCDEF0123456789ABCDEF")); // NOSONAR
    }

    @Then("The request is answered with status {int}")
    public void requestIsAnsweredWith(final int status) {
        final Integer actual = testContext().get(LAST_RESPONSE_STATUS);
        assertThat(actual).isEqualTo(status);
    }

    @Then("The response opens no session")
    public void responseOpensNoSession() {
        final Map<String, Collection<String>> headers = testContext().get(LAST_RESPONSE_HEADERS);
        assertThat(headers.entrySet()).filteredOn(header -> "set-cookie".equalsIgnoreCase(header.getKey()))
                .flatExtracting(Map.Entry::getValue).noneMatch(cookie -> cookie.toUpperCase(Locale.ROOT).startsWith("JSESSIONID"));
    }

    @Then("The audit trail of the created user does not contain its password")
    public void auditTrailOfCreatedUserHasNoPassword() {
        final PostUsersResponse user = testContext().get(TestContextKey.CREATED_SIMPLE_USER_RESPONSE);
        final String password = testContext().get(TestContextKey.CREATED_SIMPLE_USER_PASSWORD);
        final String audits = ok(() -> fineractClient.audits().retrieveAuditEntries(
                new RetrieveAuditEntriesQueryParams().actionName("CREATE").entityName("USER").resourceId(user.getResourceId()), Map.of()));

        assertThat(audits).as("audit entries of the created user").contains("USER").doesNotContain(password);
    }

    private void send(final String tenant, final Map<String, String> headers) {
        final FineractFeignClient client = FineractFeignClient.builder().baseUrl(apiProperties.getBaseUrl() + "/fineract-provider/api/")
                .withoutCredentials().tenantId(tenant).disableSslVerification(true).connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout((int) apiProperties.getReadTimeout(), TimeUnit.SECONDS).build();
        try (Response response = client.create(RawOfficeApi.class).office(headers)) {
            testContext().set(LAST_RESPONSE_STATUS, response.status());
            testContext().set(LAST_RESPONSE_HEADERS, response.headers());
        }
    }

    private static String unsignedToken(final String tenant) {
        final Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        final long now = System.currentTimeMillis() / 1000;
        final String header = "{\"alg\":\"RS256\",\"typ\":\"JWT\"}";
        final String claims = "{\"sub\":\"mifos\",\"tenant\":\"" + tenant + "\",\"scope\":[\"ALL_FUNCTIONS\"],\"iat\":" + now + ",\"exp\":"
                + (now + 300) + "}";
        return encoder.encodeToString(header.getBytes(StandardCharsets.UTF_8)) + "."
                + encoder.encodeToString(claims.getBytes(StandardCharsets.UTF_8)) + "."
                + encoder.encodeToString("not-a-signature".getBytes(StandardCharsets.UTF_8)); // NOSONAR credential
    }

    private static String basic(final String username, final String password) {
        return "Basic " + Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Returns the raw response, so that the status and the headers can be checked whatever they are.
     */
    public interface RawOfficeApi {

        @RequestLine("GET /v1/offices/1")
        Response office(@HeaderMap Map<String, String> headers);
    }
}
