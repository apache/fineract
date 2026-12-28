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
package org.apache.fineract.integrationtests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * FINERACT-3571: a request that {@code TenantAwareBasicAuthenticationFilter} rejects (wrong credentials: 401, missing
 * tenant: 400) must carry the same CORS and security headers as an accepted request.
 * <p>
 * The filter writes the rejection itself and does not call the rest of the chain. If it runs before Spring's
 * {@code HeaderWriterFilter} and {@code CorsFilter}, as it did when it was registered before
 * {@code SecurityContextHolderFilter} in {@code SecurityConfig}, the rejection leaves without those headers. A browser
 * client on another origin then cannot read the status and reports a connection error instead of "wrong password". Keep
 * the filter registered after {@code CorsFilter}.
 */
public class RejectedRequestHeadersIntegrationTest {

    private static final String ORIGIN = "https://cors-check.example";
    private static final String OFFICES_PATH = "/fineract-provider/api/v1/offices";
    private static final List<String> SECURITY_HEADERS = List.of("X-Content-Type-Options", "X-Frame-Options", "Cache-Control");

    private static HttpClient httpClient;

    @BeforeAll
    public static void setupHttpClient() throws GeneralSecurityException {
        // The test server uses a self-signed certificate.
        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(null, new TrustManager[] { new TrustAllCertificates() }, new SecureRandom());
        httpClient = HttpClient.newBuilder().sslContext(sslContext).connectTimeout(Duration.ofSeconds(30)).build();
    }

    @Test
    public void shouldIncludeCorsAndSecurityHeadersWhenCredentialsAreWrong() throws IOException, InterruptedException {
        // A user that does not exist, so the failed login cannot count towards locking out a real user.
        String unknownUser = Utils.uniqueRandomStringGenerator("cors", 8);
        HttpResponse<String> rejected = get(basicAuth(unknownUser, "wrong-password"), ConfigProperties.Backend.TENANT);

        assertEquals(401, rejected.statusCode());
        assertSameHeadersAsAcceptedRequest(rejected);
    }

    @Test
    public void shouldIncludeCorsAndSecurityHeadersWhenTenantIsMissing() throws IOException, InterruptedException {
        HttpResponse<String> rejected = get(basicAuth(ConfigProperties.Backend.USERNAME, ConfigProperties.Backend.PASSWORD), null);

        assertEquals(400, rejected.statusCode());
        assertSameHeadersAsAcceptedRequest(rejected);
    }

    private static void assertSameHeadersAsAcceptedRequest(HttpResponse<String> rejected) throws IOException, InterruptedException {
        HttpResponse<String> accepted = get(basicAuth(ConfigProperties.Backend.USERNAME, ConfigProperties.Backend.PASSWORD),
                ConfigProperties.Backend.TENANT);
        assertEquals(200, accepted.statusCode());

        assertEquals(Optional.of(ORIGIN), rejected.headers().firstValue("Access-Control-Allow-Origin"),
                "The rejection has no CORS header: TenantAwareBasicAuthenticationFilter must run after CorsFilter");
        for (String header : SECURITY_HEADERS) {
            Optional<String> expected = accepted.headers().firstValue(header);
            assertTrue(expected.isPresent(), "An accepted request should carry " + header);
            assertEquals(expected, rejected.headers().firstValue(header),
                    "The rejection lacks " + header + ": TenantAwareBasicAuthenticationFilter must run after HeaderWriterFilter");
        }
    }

    private static HttpResponse<String> get(String authorization, String tenant) throws IOException, InterruptedException {
        URI uri = URI.create(ConfigProperties.Backend.PROTOCOL + "://" + ConfigProperties.Backend.HOST + ":" + ConfigProperties.Backend.PORT
                + OFFICES_PATH);
        HttpRequest.Builder request = HttpRequest.newBuilder(uri).GET().header("Origin", ORIGIN).header("Authorization", authorization);
        if (tenant != null) {
            request.header("Fineract-Platform-TenantId", tenant);
        }
        return httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String basicAuth(String username, String password) {
        return "Basic " + Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Extends {@link X509ExtendedTrustManager}, not {@code X509TrustManager}: for a plain one, {@link HttpClient} would
     * still check the certificate's host name.
     */
    private static final class TrustAllCertificates extends X509ExtendedTrustManager {

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {}

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {}

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket) {}

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket) {}

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine) {}

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine) {}

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
