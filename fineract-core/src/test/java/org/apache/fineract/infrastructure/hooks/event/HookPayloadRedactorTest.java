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
package org.apache.fineract.infrastructure.hooks.event;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HookPayloadRedactorTest {

    @Test
    void passwordsOfAUserCommandAreMasked() {
        final String payload = """
                {"entityName":"USER","actionName":"CHANGEPWD","request":{"password":"Secret#1","repeatPassword":"Secret#1"},
                 "response":{"changes":{"passwordEncoded":"{bcrypt}$2a$10$x"}}}"""; // NOSONAR

        final String redacted = HookPayloadRedactor.redact(payload);

        assertThat(redacted).doesNotContain("Secret#1").doesNotContain("bcrypt").contains("\"entityName\":\"USER\"")
                .contains("\"password\":\"***\"").contains("\"repeatPassword\":\"***\"").contains("\"passwordEncoded\":\"***\"");
    }

    @Test
    void secretsAreMaskedAtAnyDepthAndInArrays() {
        final String payload = """
                {"request":{"config":{"SMS Provider Token":"tok-1","Api Key":"key-1","Payload URL":"https://example.org/x"},
                 "items":[{"client_secret":"s-1","name":"kept"}]}}"""; // NOSONAR

        final String redacted = HookPayloadRedactor.redact(payload);

        assertThat(redacted).doesNotContain("tok-1").doesNotContain("key-1").doesNotContain("s-1").contains("https://example.org/x")
                .contains("\"name\":\"kept\"");
    }

    @ParameterizedTest
    @ValueSource(strings = { "password", "newPassword", "repeat_password", "clientSecret", "accessToken", "SMS Provider Token", "api-key",
            "Authorization", "pin", "otp" })
    void sensitiveFieldNames(final String name) {
        assertThat(HookPayloadRedactor.isSensitive(name)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "username", "clientId", "otp-token-length", "tokenTime", "mapping", "shipping", "description" })
    void ordinaryFieldNames(final String name) {
        assertThat(HookPayloadRedactor.isSensitive(name)).isFalse();
    }

    @Test
    void nullValuesStayNull() {
        assertThat(HookPayloadRedactor.redact("{\"password\":null}")).isEqualTo("{\"password\":null}");
    }

    @Test
    void aPayloadThatIsNotJsonIsNotSent() {
        assertThat(HookPayloadRedactor.redact("password=Secret#1")).isEqualTo("{}"); // NOSONAR
    }

    @Test
    void theEventCarriesTheMaskedPayload() {
        final HookEvent event = new HookEvent(new HookEventSource("USER", "CREATE"), "{\"request\":{\"password\":\"Secret#1\"}}", null, // NOSONAR
                null);

        assertThat(event.getPayload()).doesNotContain("Secret#1");
    }

    @Test
    void valuesInValidationErrorsOfSensitiveParametersAreMasked() {
        final String payload = """
                {"entityName":"USER","actionName":"CREATE","response":{"errors":[
                 {"parameterName":"repeatPassword","value":"Secret#2","args":[{"value":"Secret#2"},{"value":"Secret#1"}]},
                 {"parameterName":"password","value":"Secret#1","args":[{"value":"Secret#1"},{"value":"^.{8,}$"}]},
                 {"parameterName":"username","value":"jdoe","args":[{"value":"jdoe"}]}]}}"""; // NOSONAR

        final String redacted = HookPayloadRedactor.redact(payload);

        assertThat(redacted).doesNotContain("Secret#1").doesNotContain("Secret#2").contains("\"parameterName\":\"repeatPassword\"")
                .contains("\"value\":\"jdoe\"");
    }

    @Test
    void flagsAboutPasswordsKeepTheirValue() {
        final String redacted = HookPayloadRedactor.redact("""
                {"request":{"passwordNeverExpires":true,"sendPasswordToEmail":false}}""");

        assertThat(redacted).contains("\"passwordNeverExpires\":true").contains("\"sendPasswordToEmail\":false");
    }

    @Test
    void numbersKeepTheirPrecision() {
        final String redacted = HookPayloadRedactor.redact("""
                {"principal":10000.00,"large":12345678901234567890.123,"count":3}""");

        assertThat(redacted).contains("10000.00").contains("12345678901234567890.123").contains("\"count\":3");
    }

    @ParameterizedTest
    @ValueSource(strings = { "s3_access_key", "s3_secret_key", "tenant_app_key", "server_key", "subscriptionKey", "SMTP_PASSWORD" })
    void secretsOfTheExternalServicesAreMasked(final String name) {
        assertThat(HookPayloadRedactor.maskRequest("{\"" + name + "\":\"abc\",\"host\":\"h\"}"))
                .isEqualTo("{\"" + name + "\":\"***\",\"host\":\"h\"}");
        assertThat(HookPayloadRedactor.maskRequest("{\"configkey\":\"" + name + "\",\"value\":\"abc\"}"))
                .isEqualTo("{\"configkey\":\"" + name + "\",\"value\":\"***\"}");
    }

    @ParameterizedTest
    @ValueSource(strings = { "{ \"amount\": 1.50, \"name\": \"Loan\", \"value\": 5 }", "not json", "", "{\"key\":\"a\"}" })
    void aRequestWithoutSecretsIsNotChanged(final String request) {
        assertThat(HookPayloadRedactor.maskRequest(request)).isSameAs(request);
    }
}
